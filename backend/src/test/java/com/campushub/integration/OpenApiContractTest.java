package com.campushub.integration;

import com.campushub.evaluation.service.EvaluationService;
import com.campushub.notification.service.NotificationService;
import com.campushub.pickup.service.PickupService;
import com.campushub.point.service.PointService;
import com.campushub.user.service.AuthService;
import com.campushub.user.service.UserService;
import com.campushub.verification.service.VerificationReviewService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Yaml;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 从真实 Web 映射导出契约；业务服务替身使导出不依赖数据库或服务器配置。 */
@SpringBootTest(properties = {
        "springdoc.api-docs.enabled=true",
        "spring.config.location=file:src/main/resources/application.yaml,classpath:application.yaml",
        "spring.config.import=",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration"
})
@AutoConfigureMockMvc
class OpenApiContractTest {
    @MockitoBean private com.campushub.file.task.FileCleanup fileCleanup;
    @MockitoBean private org.springframework.security.core.userdetails.UserDetailsService identityLoader;

    @Autowired private MockMvc mvc;
    @Autowired @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;
    @MockitoBean private AuthService authService;
    @MockitoBean private com.campushub.user.store.LoginAttemptStore loginAttempts;
    @MockitoBean private UserService userService;
    @MockitoBean private VerificationReviewService verificationReviewService;
    @MockitoBean private PickupService pickupService;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private EvaluationService evaluationService;
    @MockitoBean private PointService pointService;

    @Test
    void exportAndVerifyContract() throws Exception {
        String yaml = mvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Path output = Path.of("target/openapi.yaml");
        Files.createDirectories(output.getParent());
        Files.writeString(output, yaml);
        JsonNode spec = Yaml.mapper().readTree(yaml);

        assertThat(spec.at("/servers/0/url").asText()).isEqualTo("/api/v1");
        var streamEvents = spec.at("/paths/~1users~1me~1notifications~1stream/get/responses/200/content/text~1event-stream/schema/oneOf");
        assertThat(streamEvents.size()).isEqualTo(2);
        assertThat(streamEvents.at("/0/type").asText()).isEqualTo("boolean");
        assertThat(streamEvents.at("/1/$ref").asText()).isEqualTo("#/components/schemas/NotificationUpdate");
        assertThat(spec.at("/components/securitySchemes/bearerAuth/scheme").asText()).isEqualTo("bearer");
        assertThat(spec.at("/paths/~1auth~1refresh/post/parameters").toString()).contains("X-XSRF-TOKEN", "campushub-refresh");
        assertThat(spec.at("/components/schemas/LoginSession/properties/expiresIn/type").asText()).isEqualTo("integer");
        assertThat(spec.at("/paths/~1auth~1login/post/responses/429/headers/Retry-After/schema/type").asText())
                .isEqualTo("integer");
        assertThat(spec.at("/paths/~1auth~1login/post/responses/429/headers/Retry-After/schema/minimum").asInt())
                .isEqualTo(1);
        assertThat(spec.at("/paths/~1auth~1refresh/post/responses/429").isMissingNode()).isTrue();
        Set<String> mappedOperations = new HashSet<>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            if (!handler.getBeanType().getPackageName().startsWith("com.campushub.")) return;
            boolean authenticated = handler.hasMethodAnnotation(SecurityRequirement.class);
            for (String path : mapping.getPatternValues()) {
                mapping.getMethodsCondition().getMethods().forEach(method -> {
                    String verb = method.name().toLowerCase();
                    mappedOperations.add(verb + " " + path);
                    JsonNode operation = spec.path("paths").path(path).path(verb);
                    assertThat(operation.isMissingNode()).as(verb + " " + path).isFalse();
                    assertThat(operation.path("summary").asText()).isNotBlank();
                    assertThat(operation.path("security").toString().contains("bearerAuth"))
                            .as("Authentication of " + verb + " " + path).isEqualTo(authenticated);
                    operation.path("parameters").forEach(parameter -> {
                        assertThat(parameter.path("name").asText())
                                .isNotIn("me", "admin", "currentUserId", "authStatus");
                    });
                    assertThat(operation.at("/responses/200").isMissingNode()).isFalse();
                    assertThat(operation.at("/responses/200/headers/X-Request-Id/schema/format").asText()).isEqualTo("uuid");
                    assertThat(operation.at("/responses/400/headers/X-Request-Id/schema/format").asText()).isEqualTo("uuid");
                    assertThat(operation.at("/responses/400/content/application~1json/schema/$ref").asText())
                            .isEqualTo("#/components/schemas/ErrorResponse");
                });
            }
        });
        int exportedCount = 0;
        for (JsonNode path : spec.path("paths")) exportedCount += path.size();
        assertThat(exportedCount).isEqualTo(mappedOperations.size());
        assertThat(spec.path("components").path("schemas").has("CurrentUserContext")).isFalse();
        assertReferencesResolve(spec, spec);

        JsonNode hall = spec.path("paths").path("/pickup-requests").path("get");
        Set<String> queryNames = new HashSet<>();
        hall.path("parameters").forEach(p -> queryNames.add(p.path("name").asText()));
        assertThat(queryNames).containsExactlyInAnyOrder("campus", "rewardType", "page", "pageSize");
        JsonNode upload = resolve(spec, spec.path("paths").path("/pickup-requests").path("post")
                .at("/requestBody/content/multipart~1form-data/schema"));
        assertThat(upload.path("properties").has("pickupCredential")).isTrue();
        assertThat(upload.path("properties").has("campus")).isTrue();
        assertThat(upload.path("required").toString()).contains("pickupCredential", "campus", "acceptDeadline");
        assertThat(upload.path("properties").has("rewardAmountConsistent")).isFalse();
        assertThat(spec.at("/components/schemas/EvaluationCreateRequest/properties")
                .has("contentConsistentForBad")).isFalse();
        assertThat(spec.at("/components/schemas/AdminHandleRequest/properties")
                .has("reasonValidForReject")).isFalse();
        assertThat(spec.path("paths").path("/pickup-requests").path("post")
                .at("/requestBody/required").asBoolean()).isTrue();
        JsonNode verification = spec.path("paths").path("/users/me/verification").path("post")
                .at("/requestBody/content/multipart~1form-data/schema");
        assertThat(verification.path("required").toString()).contains("studentId", "realName", "verificationImage");
        JsonNode profile = resolve(spec, spec.path("paths").path("/users/me/profile").path("put")
                .at("/requestBody/content/multipart~1form-data/schema"));
        assertThat(profile.path("properties").has("avatar")).isTrue();
        assertThat(profile.path("required").isMissingNode() || profile.path("required").isEmpty()).isTrue();
        assertThat(spec.path("components").path("schemas").path("ErrorResponse").path("required").toString())
                .contains("code", "message", "data", "errors");
        assertThat(spec.path("paths").path("/pickup-requests/{pickupId}/cancel").path("post")
                .at("/requestBody/required").asBoolean()).isFalse();
        assertThat(spec.path("paths").path("/users/{userId}/avatar").path("get")
                .at("/responses/200/content/image~1png/schema/format").asText()).isEqualTo("binary");

        JsonNode publicProfile = spec.at("/components/schemas/UserPublicProfile");
        assertThat(publicProfile.at("/properties/verified/type").asText()).isEqualTo("boolean");
        assertThat(publicProfile.path("required").toString()).contains("verified");
        assertThat(publicProfile.path("properties").has("authStatus")).isFalse();
        assertThat(spec.at("/components/schemas/UserMeResponse/properties/authStatus").isMissingNode()).isFalse();

        assertThat(spec.path("openapi").asText()).startsWith("3.1.");
        JsonNode schemas = spec.at("/components/schemas");
        assertThat(schemas.at("/UserMeResponse/properties/userId/type").asText()).isEqualTo("string");
        assertThat(schemas.at("/UserMeResponse/properties/pointBalance/type").asText()).isEqualTo("integer");
        assertThat(schemas.at("/PageResultPickupSummary/properties/total/type").asText()).isEqualTo("integer");
        assertThat(schemas.at("/ApiResponseVoid/properties/data/type").asText()).isEqualTo("null");
        assertThat(schemas.at("/ErrorResponse/properties/data/type").asText()).isEqualTo("null");
        assertThat(schemas.at("/UserSummary/properties/ratingSummary/anyOf/1/type").asText()).isEqualTo("null");
        assertThat(schemas.at("/EvaluationEligibility/properties/reason/enum").toString())
                .contains("null").doesNotContain("ACCOUNT_NOT_ALLOWED");
        assertThat(schemas.at("/PickupSummary/properties/rewardAmount/type").toString()).contains("integer", "null");
        assertThat(schemas.at("/PickupSummary/properties/createdAt/format").asText()).isEqualTo("local-date-time");
        assertThat(schemas.at("/PickupSummary/properties/campus/enum").toString())
                .contains("GULOU", "XIANLIN", "PUKOU", "SUZHOU");
        schemas.forEach(schema -> {
            if (schema.path("properties").has("requestId")) {
                assertThat(schema.path("required").toString()).contains("requestId", "data", "code", "message");
            }
        });

        if (Boolean.parseBoolean(System.getProperty("openapi.check", "true"))) {
            assertThat(yaml).as("Regenerate docs/openapi.yaml using the README command")
                    .isEqualTo(Files.readString(Path.of("../docs/openapi.yaml")));
        }
    }

    private JsonNode resolve(JsonNode root, JsonNode node) {
        return node.has("$ref") ? root.at(node.path("$ref").asText().substring(1)) : node;
    }

    private void assertReferencesResolve(JsonNode root, JsonNode node) {
        if (node.has("$ref")) {
            assertThat(resolve(root, node).isMissingNode()).as(node.path("$ref").asText()).isFalse();
        }
        node.forEach(child -> assertReferencesResolve(root, child));
    }
}
