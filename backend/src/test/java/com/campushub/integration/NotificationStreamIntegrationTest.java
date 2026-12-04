package com.campushub.integration;

import com.campushub.notification.dto.NotificationUpdate;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.service.NotificationService;
import com.campushub.user.mapper.UserMapper;
import com.campushub.user.service.AuthService;
import com.campushub.user.session.RefreshCredential;
import com.campushub.user.store.RefreshSessionStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "CAMPUSHUB_TEST_DB_URL", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.location=file:src/main/resources/application.yaml,classpath:application.yaml",
        "spring.config.import=",
        "spring.datasource.url=${CAMPUSHUB_TEST_DB_URL}",
        "spring.datasource.username=${CAMPUSHUB_TEST_DB_USERNAME}",
        "spring.datasource.password=${CAMPUSHUB_TEST_DB_PASSWORD}",
        "spring.sql.init.mode=never"
})
@Import(NotificationStreamIntegrationTest.FailingConverter.class)
class NotificationStreamIntegrationTest {
    @LocalServerPort int port;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean AuthService auth;
    @Autowired UserMapper users;
    @Autowired NotificationService notices;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JwtEncoder encoder;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired RefreshSessionStore sessions;
    private final java.util.Map<Long, RefreshCredential> credentials = new java.util.HashMap<>();
    private final List<Long> ids = new ArrayList<>();
    private final HttpClient http = HttpClient.newHttpClient();

    @AfterEach void cleanup() {
        for (Long id : ids) {
            sessions.revoke(credentials.get(id));
            jdbc.update("DELETE FROM notifications WHERE receiver_id = ?", id);
            jdbc.update("DELETE FROM point_accounts WHERE user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test void streamRequiresBearerIdentityAndRejectsExpiredTokens() throws Exception {
        var anonymous = http.send(request().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(json.readTree(anonymous.body()).path("code").asText()).isEqualTo("AUTHENTICATION_REQUIRED");
        long id = register();
        var expired = http.send(request().header("Authorization", "Bearer " + token(id, Instant.now().minusSeconds(2)))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(expired.statusCode()).isEqualTo(401);
    }

    @Test void committedNotificationsReachOnlyTheReceiverAndSynchronizeReadAcrossTabs() throws Exception {
        long receiver = register();
        long other = register();
        try (var first = connect(receiver); var second = connect(receiver)) {
            assertThat(first.next().asBoolean()).isTrue();
            assertThat(second.next().asBoolean()).isTrue();
            var tx = new TransactionTemplate(transactions);
            tx.executeWithoutResult(status -> {
                notices.createNotice(receiver, NotificationType.SYSTEM, "rolled back", "内容", null, null);
                status.setRollbackOnly();
            });
            tx.executeWithoutResult(status ->
                    notices.createNotice(other, NotificationType.SYSTEM, "other user", "内容", null, null));
            tx.executeWithoutResult(status ->
                    notices.createNotice(receiver, NotificationType.SYSTEM, "committed", "内容", null, null));
            var update = first.next();
            assertThat(update.at("/notification/title").asText()).isEqualTo("committed");
            assertThat(update.at("/notification/readStatus").asText()).isEqualTo("UNREAD");
            assertThat(update.path("total").asInt()).isEqualTo(2);
            assertThat(second.next()).isEqualTo(update);

            long noticeId = update.at("/notification/notificationId").asLong();
            notices.markRead(noticeId, receiver);
            var read = first.next();
            assertThat(read.at("/notification/readStatus").asText()).isEqualTo("READ");
            assertThat(read.path("unreadCount").asInt()).isEqualTo(1);
            assertThat(second.next()).isEqualTo(read);
        }
        try (var reconnect = connect(receiver)) {
            assertThat(reconnect.next().asBoolean()).isTrue();
            var response = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port
                    + "/api/v1/users/me/notifications?page=1&pageSize=10"))
                    .header("Authorization", "Bearer " + token(receiver, Instant.now().plusSeconds(60))).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            var page = json.readTree(response.body()).path("data");
            assertThat(page.path("total").asInt()).isEqualTo(2);
            assertThat(page.at("/list/0/title").asText()).isEqualTo("committed");
            assertThat(page.at("/list/0/readStatus").asText()).isEqualTo("READ");
        }
    }

    @Test void streamSurvivesAccessExpiryAndEndsWhenItsSessionIsRevoked() throws Exception {
        long id = register();
        try (var stream = new Probe(token(id, Instant.now().plusSeconds(2)))) {
            assertThat(stream.next().asBoolean()).isTrue();
            Thread.sleep(2200);
            new TransactionTemplate(transactions).executeWithoutResult(status ->
                    notices.createNotice(id, NotificationType.SYSTEM, "after access expiry", "内容", null, null));
            assertThat(stream.next().at("/notification/title").asText()).isEqualTo("after access expiry");
            auth.logout(credentials.get(id).value());
            assertThat(stream.next()).isNull();
            var response = http.send(request().header("Authorization", "Bearer " + token(id, Instant.now().plusSeconds(60))).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(401);
        }
    }

    @Test void rotationPreservesConnectionsAndReplayRevokesAllTabsOfOnlyThatSession() throws Exception {
        long id = register();
        var otherSession = auth.login(users.selectById(id).getUsername(), "TestPass123", null);
        try (var first = connect(id); var second = connect(id);
                var other = new Probe(otherSession.access().getToken())) {
            first.next(); second.next(); other.next();
            var refreshed = auth.refresh(credentials.get(id).value());
            assertThat(RefreshCredential.parse(refreshed.refreshToken()).sessionId())
                    .isEqualTo(credentials.get(id).sessionId());
            new TransactionTemplate(transactions).executeWithoutResult(status ->
                    notices.createNotice(id, NotificationType.SYSTEM, "after rotation", "内容", null, null));
            assertThat(first.next().at("/notification/title").asText()).isEqualTo("after rotation");
            second.next(); other.next();
            assertThatThrownBy(() -> auth.refresh(credentials.get(id).value()))
                    .isInstanceOf(com.campushub.common.error.BusinessException.class);
            assertThat(first.next()).isNull();
            assertThat(second.next()).isNull();
            new TransactionTemplate(transactions).executeWithoutResult(status ->
                    notices.createNotice(id, NotificationType.SYSTEM, "other session", "内容", null, null));
            assertThat(other.next().at("/notification/title").asText()).isEqualTo("other session");
        } finally {
            auth.logout(otherSession.refreshToken());
        }
    }

    @Test void streamEndsAtTheLoginSessionsFinalExpiry() throws Exception {
        long id = register();
        sessions.replace(null, credentials.get(id), id, Instant.now().plusSeconds(2));
        try (var stream = connect(id)) {
            assertThat(stream.next().asBoolean()).isTrue();
            assertThat(stream.next()).isNull();
        }
    }

    @Test void revocationDuringSessionValidationReturns401Json() throws Exception {
        long id = register();
        String sessionId = credentials.get(id).sessionId();
        org.mockito.Mockito.doAnswer(call -> {
            var expiresAt = call.callRealMethod();
            auth.logout(credentials.get(id).value());
            return expiresAt;
        }).when(auth).requireActiveSession(sessionId, id);
        var response = http.send(request().header("Authorization", "Bearer " + token(id, Instant.now().plusSeconds(60)))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("content-type").orElse("")).startsWith("application/json");
        assertThat(json.readTree(response.body()).path("code").asText()).isEqualTo("AUTHENTICATION_REQUIRED");
        org.mockito.Mockito.verify(auth).requireActiveSession(sessionId, id);
    }

    @Test void serializationFailureEndsTheHttpResponse() throws Exception {
        long id = register();
        try (var stream = connect(id)) {
            assertThat(stream.next().asBoolean()).isTrue();
            new TransactionTemplate(transactions).executeWithoutResult(status ->
                    notices.createNotice(id, NotificationType.SYSTEM, "serialization failure", "内容", null, null));
            try {
                assertThat(stream.next()).isNull();
            } catch (java.util.concurrent.ExecutionException exception) {
                assertThat(exception.getCause()).isInstanceOf(java.io.IOException.class);
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FailingConverter implements WebMvcConfigurer {
        @Autowired ObjectMapper json;
        @Override public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
            converters.add(0, new AbstractHttpMessageConverter<NotificationUpdate>(MediaType.APPLICATION_JSON) {
                @Override protected boolean supports(Class<?> type) { return type == NotificationUpdate.class; }
                @Override protected NotificationUpdate readInternal(Class<? extends NotificationUpdate> type,
                        HttpInputMessage input) { throw new UnsupportedOperationException(); }
                @Override protected void writeInternal(NotificationUpdate update, HttpOutputMessage output)
                        throws java.io.IOException {
                    if ("serialization failure".equals(update.notification().getTitle())) {
                        throw new HttpMessageNotWritableException("Test converter failure");
                    }
                    output.getBody().write(json.writeValueAsBytes(update));
                }
            });
        }
    }

    private long register() {
        String username = "sse" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        auth.register(username, "TestPass123");
        long id = users.selectByUsername(username).getId();
        ids.add(id);
        var credential = RefreshCredential.create();
        sessions.replace(null, credential, id, Instant.now().plusSeconds(3600));
        credentials.put(id, credential);
        return id;
    }

    private String token(long id, Instant expires) {
        var claims = JwtClaimsSet.builder().subject(Long.toString(id)).issuedAt(Instant.now().minusSeconds(10))
                .expiresAt(expires).claim("sid", credentials.get(id).sessionId()).claim("role", "USER").claim("authStatus", "UNVERIFIED").build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/users/me/notifications/stream"))
                .timeout(java.time.Duration.ofSeconds(8)).header("Accept", "text/event-stream");
    }

    private Probe connect(long id) throws Exception { return new Probe(token(id, Instant.now().plusSeconds(60))); }

    private final class Probe implements AutoCloseable {
        final java.io.InputStream input;
        final BufferedReader reader;
        final java.util.concurrent.ExecutorService reading = Executors.newSingleThreadExecutor();
        Probe(String token) throws Exception {
            var response = http.send(request().header("Authorization", "Bearer " + token).build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("content-type").orElse("")).startsWith("text/event-stream");
            assertThat(response.headers().firstValue("x-accel-buffering")).contains("no");
            assertThat(response.headers().allValues("cache-control"))
                    .flatExtracting(value -> List.of(value.split(",")))
                    .extracting(String::trim).contains("no-store");
            input = response.body();
            reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        JsonNode next() throws Exception {
            return reading.submit(() -> {
                var data = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty() && !data.isEmpty()) return json.readTree(data.toString());
                    if (line.startsWith("data:")) data.append(line.substring(5)).append('\n');
                }
                return null;
            }).get(6, TimeUnit.SECONDS);
        }
        @Override public void close() throws Exception {
            input.close();
            reading.shutdownNow();
        }
    }
}
