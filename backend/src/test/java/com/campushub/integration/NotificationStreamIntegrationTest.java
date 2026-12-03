package com.campushub.integration;

import com.campushub.notification.*;
import com.campushub.user.*;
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
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
class NotificationStreamIntegrationTest {
    @LocalServerPort int port;
    @Autowired AuthService auth;
    @Autowired UserMapper users;
    @Autowired NotificationService notices;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JwtEncoder encoder;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    private final List<Long> ids = new ArrayList<>();
    private final HttpClient http = HttpClient.newHttpClient();

    @AfterEach void cleanup() {
        for (Long id : ids) {
            jdbc.update("DELETE FROM notifications WHERE receiver_id = ?", id);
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
            var snapshot = first.next();
            second.next();
            assertThat(snapshot.path("list").size()).isEqualTo(1);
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
            var snapshot = reconnect.next();
            assertThat(snapshot.path("total").asInt()).isEqualTo(2);
            assertThat(snapshot.at("/list/0/title").asText()).isEqualTo("committed");
            assertThat(snapshot.at("/list/0/readStatus").asText()).isEqualTo("READ");
        }
    }

    @Test void streamEndsWhenItsAccessTokenExpires() throws Exception {
        long id = register();
        try (var stream = new Probe(token(id, Instant.now().plusSeconds(2)))) {
            assertThat(stream.next().path("total").asInt()).isEqualTo(1);
            assertThat(stream.next()).isNull();
        }
    }

    private long register() {
        String username = "sse" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        auth.register(username, "TestPass123");
        long id = users.selectByUsername(username).getId();
        ids.add(id);
        return id;
    }

    private String token(long id, Instant expires) {
        var claims = JwtClaimsSet.builder().subject(Long.toString(id)).issuedAt(Instant.now().minusSeconds(10))
                .expiresAt(expires).claim("role", "USER").claim("authStatus", "UNVERIFIED").build();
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
            input = response.body();
            reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        JsonNode next() throws Exception {
            return reading.submit(() -> {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("data:")) return json.readTree(line.substring(5));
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
