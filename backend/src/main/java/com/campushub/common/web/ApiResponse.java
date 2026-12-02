package com.campushub.common.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

@Getter
@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(requiredProperties = {"code", "message", "data", "requestId"})
public final class ApiResponse<T> {
    @Schema(allowableValues = "SUCCESS")
    private final String code = "SUCCESS";
    private final String message = "请求成功";
    private final T data;
    private final String requestId;

    private ApiResponse(T data, String requestId) {
        this.data = data;
        this.requestId = requestId;
    }

    public static <T> ApiResponse<T> ok(T data, String requestId) {
        return new ApiResponse<>(data, requestId);
    }

    public static ApiResponse<Void> ok(String requestId) {
        return ok(null, requestId);
    }
}
