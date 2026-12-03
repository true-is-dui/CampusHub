package com.campushub.common.error;

import lombok.Getter;

@Getter
public class LoginRateLimitException extends BusinessException {
    private final long retryAfterSeconds;

    public LoginRateLimitException(long retryAfterSeconds) {
        super(ErrorCode.LOGIN_RATE_LIMITED);
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
