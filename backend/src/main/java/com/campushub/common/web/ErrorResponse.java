package com.campushub.common.web;

import com.campushub.common.enums.ErrorCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Getter;

@Getter
@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(requiredProperties = {"code", "message", "data", "errors", "requestId"})
public final class ErrorResponse {
    private final ErrorCode code;
    private final String message;
    @Schema(types = {"null"}, description = "固定为 null")
    private final Object data = null;
    private final List<ValidationError> errors;
    private final String requestId;

    private ErrorResponse(ErrorCode code, String message, List<ValidationError> errors, String requestId) {
        this.code = code;
        this.message = message;
        this.errors = List.copyOf(errors);
        this.requestId = requestId;
        if ((code == ErrorCode.VALIDATION_FAILED) == errors.isEmpty()) {
            throw new IllegalArgumentException("Validation details must accompany VALIDATION_FAILED");
        }
    }

    public static ErrorResponse of(ErrorCode code, String message, String requestId) {
        return new ErrorResponse(code, message, List.of(), requestId);
    }

    public static ErrorResponse validation(List<ValidationError> errors, String requestId) {
        return new ErrorResponse(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.getDefaultMessage(),
                errors, requestId);
    }
}
