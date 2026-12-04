package com.campushub.integration;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.notification.service.NotificationService;
import com.campushub.pickup.service.PickupService;
import com.campushub.point.service.PointService;
import com.campushub.security.SessionCookie;
import com.campushub.user.entity.User;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.mapper.UserMapper;
import com.campushub.user.service.AccessTokenService;
import com.campushub.user.service.AuthService;
import com.campushub.user.service.UserService;
import com.campushub.user.session.RefreshCredential;
import com.campushub.user.store.RefreshSessionStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.config.location=file:src/main/resources/application.yaml,classpath:application.yaml",
        "spring.config.import=",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "SPRING_DATA_REDIS_PORT", matches = ".+")
class AuthSessionIntegrationTest {
    @MockitoBean private com.campushub.file.task.FileCleanup fileCleanup;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired StringRedisTemplate redis;
    @Autowired PasswordEncoder passwords;
    @Autowired RefreshSessionStore sessions;
    @Autowired JwtDecoder decoder;
    @Autowired AuthService auth;
    @Autowired ApplicationContext context;
    @MockitoSpyBean AccessTokenService accessTokens;
    @MockitoBean UserMapper users;
    @MockitoBean UserService userService;
    @MockitoBean NotificationService notices;
    @MockitoBean com.campushub.notification.stream.NotificationStreams streams;
    @MockitoBean PickupService pickups;
    @MockitoBean PointService points;
    private Cookie csrf;
    private final List<String> keys = new ArrayList<>();

    @BeforeEach
    void prepare() throws Exception {
        var user = new User();
        user.setId(7L);
        user.setUsername("alice");
        user.setPasswordHash(passwords.encode("Passw0rd"));
        user.setRole(UserRole.USER);
        user.setAuthStatus(AuthStatus.APPROVED);
        when(users.selectByUsername("alice")).thenReturn(user);
        when(users.selectById(anyLong())).thenReturn(user);
        csrf = mvc.perform(get("/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(csrf).isNotNull();
    }

    @AfterEach
    void cleanup() {
        keys.forEach(redis::delete);
        redis.delete(redis.keys("campushub:login:*"));
    }

    @Test
    void businessRequestsDoNotReplaceCsrfCookieDuringSessionChanges() throws Exception {
        mvc.perform(get("/pickup-requests"))
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist("XSRF-TOKEN"));
        mvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().doesNotExist("XSRF-TOKEN"));
    }

    @Test
    void userLookupFailureLeavesCredentialAvailableForRetry() {
        var credential = createSession();
        User current = users.selectById(7L);
        when(users.selectById(7L)).thenThrow(new TransientDataAccessResourceException("temporary outage"))
                .thenReturn(current);
        assertThatThrownBy(() -> auth.refresh(credential.value()))
                .isInstanceOf(TransientDataAccessResourceException.class);
        assertThat(auth.refresh(credential.value()).refreshToken()).isNotEqualTo(credential.value());
    }

    @Test
    void signingFailureLeavesCredentialAvailableForRetry() {
        var credential = createSession();
        doThrow(new IllegalStateException("signing failed")).doCallRealMethod()
                .when(accessTokens).generateToken(any(), any(), any(), any());
        assertThatThrownBy(() -> auth.refresh(credential.value())).isInstanceOf(IllegalStateException.class);
        assertThat(auth.refresh(credential.value()).refreshToken()).isNotEqualTo(credential.value());
    }

    @Test
    void loginReplacesOnlyThePresentedSessionAfterSigningSucceeds() {
        var previous = createSession();
        var other = createSession();
        doThrow(new IllegalStateException("signing failed")).doCallRealMethod()
                .when(accessTokens).generateToken(any(), any(), any(), any());
        assertThatThrownBy(() -> auth.login("alice", "Passw0rd", previous.value()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(sessions.validate(previous).userId()).isEqualTo(7L);

        var login = auth.login("alice", "Passw0rd", previous.value());
        var next = RefreshCredential.parse(login.refreshToken());
        keys.add("campushub:refresh:" + next.sessionId());
        assertThat(sessions.validate(next).userId()).isEqualTo(7L);
        assertThatThrownBy(() -> sessions.validate(previous)).isInstanceOf(BusinessException.class);
        assertThat(sessions.validate(other).userId()).isEqualTo(7L);
    }

    @Test
    void logoutDuringTokenPreparationPreventsRefreshCompletion() {
        var credential = createSession();
        doAnswer(invocation -> {
            auth.logout(credential.value());
            return invocation.callRealMethod();
        }).when(accessTokens).generateToken(any(), any(), any(), any());
        assertThatThrownBy(() -> auth.refresh(credential.value())).isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED);
        assertThat(redis.hasKey("campushub:refresh:" + credential.sessionId())).isFalse();
    }

    @Test
    void redisTestsExcludeJdbcDataSource() {
        assertThat(context.getBeanNamesForType(DataSource.class, false, false)).isEmpty();
    }

    private RefreshCredential createSession() {
        var credential = RefreshCredential.create();
        keys.add("campushub:refresh:" + credential.sessionId());
        sessions.replace(null, credential, 7L, java.time.Instant.now().plusSeconds(600));
        return credential;
    }

    @Test
    void loginUsesFrameworkCredentialsAndCookieCsrf() throws Exception {
        mvc.perform(post("/auth/login").contentType("application/json")
                .content("{\"username\":\"alice\",\"password\":\"Passw0rd\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_VALIDATION_FAILED"));
        for (String name : List.of("alice", "unknown")) {
            mvc.perform(post("/auth/login").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                    .contentType("application/json").content("{\"username\":\"" + name + "\",\"password\":\"wrong\"}"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
        var login = login();
        var cookie = login.getResponse().getCookie(SessionCookie.NAME);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(cookie.getMaxAge()).isBetween(604790, 604800);
        assertThat(login.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
        String body = login.getResponse().getContentAsString();
        assertThat(body).doesNotContain(cookie.getValue());
        assertThat(json.readTree(body).at("/data/expiresIn").asInt()).isEqualTo(900);
        var stored = redis.opsForHash().entries(key(cookie));
        assertThat(stored.values()).doesNotContain(RefreshCredential.parse(cookie.getValue()).secret());
    }

    @Test
    void rotationKeepsAbsoluteExpiryAndReplayRevokesSession() throws Exception {
        Cookie first = login().getResponse().getCookie(SessionCookie.NAME);
        Object expiresAt = redis.opsForHash().get(key(first), "expiresAt");
        var result = refresh(first);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        Cookie second = result.getResponse().getCookie(SessionCookie.NAME);
        assertThat(second.getValue()).isNotEqualTo(first.getValue());
        assertThat(redis.opsForHash().get(key(first), "expiresAt")).isEqualTo(expiresAt);
        assertThat(refresh(first).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(second).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void unknownSecretDoesNotRevokeTheValidSession() throws Exception {
        Cookie valid = login().getResponse().getCookie(SessionCookie.NAME);
        var credential = RefreshCredential.parse(valid.getValue());
        Cookie forged = new Cookie(SessionCookie.NAME, RefreshCredential.next(credential.sessionId()).value());
        assertThat(refresh(forged).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(valid).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void refreshUsesCurrentAccountState() throws Exception {
        Cookie first = login().getResponse().getCookie(SessionCookie.NAME);
        var current = new User();
        current.setId(7L);
        current.setRole(UserRole.ADMIN);
        current.setAuthStatus(AuthStatus.REJECTED);
        when(users.selectById(7L)).thenReturn(current);
        var result = refresh(first);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        var token = decoder.decode(json.readTree(result.getResponse().getContentAsString()).at("/data/token").asText());
        assertThat(token.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(token.getClaimAsString("authStatus")).isEqualTo("REJECTED");
    }

    @Test
    void logoutRevokesOnlyCurrentDeviceAndExpiredSessionsCannotRefresh() throws Exception {
        Cookie first = login().getResponse().getCookie(SessionCookie.NAME);
        Cookie otherDevice = login().getResponse().getCookie(SessionCookie.NAME);
        mvc.perform(post("/auth/logout").cookie(first, csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isOk()).andExpect(cookie().maxAge(SessionCookie.NAME, 0));
        assertThat(refresh(first).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(otherDevice).getResponse().getStatus()).isEqualTo(200);
        redis.expire(key(otherDevice), Duration.ZERO);
        assertThat(refresh(otherDevice).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void concurrentReuseHasOneWinnerAndRevokesTheCompromisedSession() throws Exception {
        Cookie first = login().getResponse().getCookie(SessionCookie.NAME);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var results = executor.invokeAll(List.of(() -> refresh(first), () -> refresh(first)));
            var firstResult = (MvcResult) results.get(0).get();
            var secondResult = (MvcResult) results.get(1).get();
            assertThat(List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 401);
            assertThat(redis.hasKey(key(first))).isFalse();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void logoutAndRotationCannotRestoreRevokedSession() throws Exception {
        Cookie first = login().getResponse().getCookie(SessionCookie.NAME);
        var previous = RefreshCredential.parse(first.getValue());
        var next = RefreshCredential.next(previous.sessionId());
        var executor = Executors.newFixedThreadPool(2);
        try {
            var rotation = executor.submit(() -> {
                try { sessions.rotate(previous, next); }
                catch (BusinessException exception) {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED);
                }
            });
            var logout = executor.submit(() -> sessions.revoke(previous));
            rotation.get();
            logout.get();
            assertThat(redis.hasKey(key(first))).isFalse();
        } finally {
            executor.shutdownNow();
        }
    }

    private MvcResult login() throws Exception {
        var result = mvc.perform(post("/auth/login").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .contentType("application/json").content("{\"username\":\"alice\",\"password\":\"Passw0rd\"}"))
                .andExpect(status().isOk()).andReturn();
        keys.add(key(result.getResponse().getCookie(SessionCookie.NAME)));
        return result;
    }

    private MvcResult refresh(Cookie cookie) throws Exception {
        return mvc.perform(post("/auth/refresh").cookie(cookie, csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andReturn();
    }

    private String key(Cookie cookie) {
        return "campushub:refresh:" + RefreshCredential.parse(cookie.getValue()).sessionId();
    }
}
