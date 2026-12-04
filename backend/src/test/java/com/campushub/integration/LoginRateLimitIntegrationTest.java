package com.campushub.integration;

import com.campushub.common.error.LoginRateLimitException;
import com.campushub.notification.service.NotificationService;
import com.campushub.pickup.service.PickupService;
import com.campushub.point.service.PointService;
import com.campushub.security.SessionCookie;
import com.campushub.user.entity.User;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.mapper.UserMapper;
import com.campushub.user.service.UserService;
import com.campushub.user.session.RefreshCredential;
import com.campushub.user.store.LoginAttemptStore;
import com.campushub.user.store.RefreshSessionStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.location=file:src/main/resources/application.yaml,classpath:application.yaml",
        "spring.config.import=",
        "server.forward-headers-strategy=native",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "SPRING_DATA_REDIS_PORT", matches = ".+")
class LoginRateLimitIntegrationTest {
    @MockitoBean private com.campushub.file.task.FileCleanup fileCleanup;
    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;
    @Autowired LoginAttemptStore attempts;
    @Autowired RefreshSessionStore sessions;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;
    @Autowired TestRestTemplate http;
    @LocalServerPort int port;
    @MockitoBean UserMapper users;
    @MockitoBean UserService userService;
    @MockitoBean NotificationService notices;
    @MockitoBean com.campushub.notification.stream.NotificationStreams streams;
    @MockitoBean PickupService pickups;
    @MockitoBean PointService points;
    private Cookie csrf;

    @BeforeEach
    void prepare() throws Exception {
        var alice = new User();
        alice.setId(7L);
        alice.setUsername("alice");
        alice.setPasswordHash(passwords.encode("Passw0rd"));
        alice.setRole(UserRole.USER);
        alice.setAuthStatus(AuthStatus.APPROVED);
        when(users.selectByUsername(anyString())).thenAnswer(call ->
                List.of("alice", "ALICE", "álice", "alice ").contains(call.getArgument(0)) ? alice : null);
        csrf = mvc.perform(get("/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    @AfterEach
    void cleanup() {
        redis.delete(redis.keys("campushub:login:*"));
        redis.delete(redis.keys("campushub:refresh:*"));
    }

    @Test
    void equivalentAccountsShareCooldownAcrossAddressesAndPreserveExistingSession() throws Exception {
        Cookie session = login("alice", "Passw0rd", "192.0.2.1").andExpect(status().isOk())
                .andReturn().getResponse().getCookie(SessionCookie.NAME);
        for (String name : List.of("alice", "ALICE", "álice", "alice ")) {
            login(name, "wrong", "192.0.2.2").andExpect(status().isUnauthorized());
        }
        login("alice", "wrong", "192.0.2.3")
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"))
                .andExpect(jsonPath("$.errors").isEmpty())
                .andExpect(cookie().doesNotExist(SessionCookie.NAME));
        String key = accountKey();
        redis.expire(key, Duration.ofSeconds(30));
        login("ALICE", "Passw0rd", "192.0.2.4").andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "30"));
        assertThat(redis.getExpire(key, java.util.concurrent.TimeUnit.MILLISECONDS)).isBetween(1L, 30_000L);
        assertThat(sessions.validate(RefreshCredential.parse(session.getValue())).userId()).isEqualTo(7L);
        assertThat(redis.keys("campushub:refresh:*")).hasSize(1);
    }

    @Test
    void successfulPasswordCheckClearsFailures() throws Exception {
        for (int i = 0; i < 4; i++) login("alice", "wrong", "192.0.2.1").andExpect(status().isUnauthorized());
        assertThat(redis.getExpire(accountKey(), java.util.concurrent.TimeUnit.SECONDS)).isBetween(590L, 600L);
        login("alice", "Passw0rd", "192.0.2.1").andExpect(status().isOk());
        assertThat(redis.keys("campushub:login:account:*")).isEmpty();
        for (int i = 0; i < 4; i++) login("alice", "wrong", "192.0.2.1").andExpect(status().isUnauthorized());
        login("alice", "wrong", "192.0.2.1").andExpect(status().isTooManyRequests());
    }

    @Test
    void unknownAccountsUseTheSameFailurePolicy() throws Exception {
        for (int i = 0; i < 4; i++) login("unknown", "wrong", "192.0.2.1").andExpect(status().isUnauthorized());
        login("UNKNOWN", "wrong", "192.0.2.1").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"));
    }

    @Test
    void failureWindowAndCooldownExpireWithFreshAllowance() {
        attempts.recordFailure("account");
        String key = accountKey();
        redis.expire(key, Duration.ofMillis(1));
        await().atMost(Duration.ofSeconds(2)).until(() -> !redis.hasKey(key));
        for (int i = 0; i < 4; i++) attempts.recordFailure("account");
        assertThatThrownBy(() -> attempts.recordFailure("account")).isInstanceOf(LoginRateLimitException.class);
        redis.expire(key, Duration.ofMillis(1));
        await().atMost(Duration.ofSeconds(2)).until(() -> !redis.hasKey(key));
        attempts.checkAccount("account");
        attempts.recordFailure("account");
        assertThat(redis.opsForValue().get(key)).isEqualTo("1");
        assertThat(redis.getExpire(key, java.util.concurrent.TimeUnit.SECONDS)).isBetween(590L, 600L);
    }

    @Test
    void ipBudgetCountsInvalidBodiesAndIgnoresForgedForwardingHeaders() throws Exception {
        for (int i = 0; i < 119; i++) attempts.checkIp("192.0.2.1");
        invalidLogin("192.0.2.1", "198.51.100.1").andExpect(status().isBadRequest());
        invalidLogin("192.0.2.1", "198.51.100.2").andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"));
        invalidLogin("192.0.2.2", "198.51.100.2").andExpect(status().isBadRequest());
        String key = "campushub:login:ip:192.0.2.1";
        assertThat(redis.opsForValue().get(key)).isEqualTo("120");
        redis.expire(key, Duration.ofMillis(1));
        await().atMost(Duration.ofSeconds(2)).until(() -> !redis.hasKey(key));
        invalidLogin("192.0.2.1", "198.51.100.2").andExpect(status().isBadRequest());
        assertThat(redis.opsForValue().get(key)).isEqualTo("1");
    }

    @Test
    void concurrentRequestsRespectIpBudgetAndAccountFailureThreshold() throws Exception {
        assertThat(concurrentAccepted(180, () -> attempts.checkIp("192.0.2.1"))).isEqualTo(120);
        assertThat(concurrentAccepted(20, () -> attempts.recordFailure("account"))).isEqualTo(4);
        assertThat(redis.opsForValue().get(accountKey())).isEqualTo("cooldown");
        assertThat(redis.getExpire(accountKey(), java.util.concurrent.TimeUnit.SECONDS)).isBetween(55L, 60L);
    }

    @Test
    void nativeProxySupportUsesForwardedClientAddressOverRealHttp() {
        String base = "http://127.0.0.1:" + port + "/api/v1/auth";
        var csrfResponse = http.getForEntity(base + "/csrf", String.class);
        String cookie = csrfResponse.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";", 2)[0];
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(HttpHeaders.COOKIE, cookie);
        headers.set("X-XSRF-TOKEN", cookie.substring(cookie.indexOf('=') + 1));
        headers.set("X-Forwarded-For", "192.0.2.11");
        for (int i = 0; i < 120; i++) attempts.checkIp("192.0.2.11");
        var limited = http.postForEntity(base + "/login", new HttpEntity<>("{", headers), String.class);
        assertThat(limited.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(limited.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNotBlank();
        headers.set("X-Forwarded-For", "192.0.2.12");
        assertThat(http.postForEntity(base + "/login", new HttpEntity<>("{", headers), String.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private long concurrentAccepted(int count, Runnable operation) throws Exception {
        var executor = Executors.newFixedThreadPool(8);
        try {
            var tasks = IntStream.range(0, count).<Callable<Boolean>>mapToObj(i -> () -> {
                try {
                    operation.run();
                    return true;
                } catch (LoginRateLimitException exception) {
                    return false;
                }
            }).toList();
            long accepted = 0;
            for (var result : executor.invokeAll(tasks)) if (result.get()) accepted++;
            return accepted;
        } finally {
            executor.shutdownNow();
        }
    }

    private String accountKey() {
        var keys = redis.keys("campushub:login:account:*");
        assertThat(keys).hasSize(1);
        return keys.iterator().next();
    }

    private ResultActions login(String username, String password, String address) throws Exception {
        return mvc.perform(post("/auth/login").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .with(request -> { request.setRemoteAddr(address); return request; })
                .contentType("application/json").content(json.writeValueAsString(Map.of("username", username, "password", password))));
    }

    private ResultActions invalidLogin(String address, String forged) throws Exception {
        return mvc.perform(post("/auth/login").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .with(request -> { request.setRemoteAddr(address); return request; })
                .header("X-Forwarded-For", forged).contentType("application/json").content("{"));
    }
}
