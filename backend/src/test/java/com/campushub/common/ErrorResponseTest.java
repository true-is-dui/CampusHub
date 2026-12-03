package com.campushub.common;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.web.ErrorResponse;
import com.campushub.common.web.ValidationError;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorResponseTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void businessErrorRetainsNullDataAndEmptyDetails() {
        var code = ErrorCode.AUTHENTICATION_REQUIRED;
        var json = mapper.valueToTree(ErrorResponse.of(code, code.getDefaultMessage(), "request-id"));
        assertThat(json.path("code").asText()).isEqualTo(code.name());
        assertThat(json.has("data") && json.get("data").isNull()).isTrue();
        assertThat(json.path("errors").isArray() && json.path("errors").isEmpty()).isTrue();
        assertThat(json.path("requestId").asText()).isEqualTo("request-id");
    }

    @Test
    void validationPreservesFieldAndObjectErrors() {
        var json = mapper.valueToTree(ErrorResponse.validation(List.of(
                new ValidationError("password", "密码至少 8 位"),
                new ValidationError(null, "至少提交一个要修改的字段")), "request-id"));
        assertThat(json.path("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(json.at("/errors/0/field").asText()).isEqualTo("password");
        assertThat(json.at("/errors/1").has("field") && json.at("/errors/1/field").isNull()).isTrue();
        assertThatThrownBy(() -> ErrorResponse.validation(List.of(), "request-id"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
