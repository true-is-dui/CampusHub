package com.campushub.common.error;

import com.campushub.common.enums.ErrorCode;

import lombok.Getter;

/** 业务拒绝携带稳定错误码和可公开的提示，由 Web 层转换为响应。 */
@Getter
public class BusinessException extends RuntimeException {
    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
}
