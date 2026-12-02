package com.campushub.common;

import com.campushub.common.web.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void emptySuccessRetainsDataAndRequestId() {
        var json = mapper.valueToTree(ApiResponse.ok("request-id"));
        assertThat(json.path("code").asText()).isEqualTo("SUCCESS");
        assertThat(json.has("data") && json.get("data").isNull()).isTrue();
        assertThat(json.path("requestId").asText()).isEqualTo("request-id");
        assertThat(json.has("errors")).isFalse();
    }

    @Test
    void successPreservesBusinessData() {
        var json = mapper.valueToTree(ApiResponse.ok(Map.of("token", "abc"), "request-id"));
        assertThat(json.at("/data/token").asText()).isEqualTo("abc");
        assertThat(json.has("errors")).isFalse();
    }
}
