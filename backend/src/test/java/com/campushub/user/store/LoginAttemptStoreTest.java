package com.campushub.user.store;

import com.campushub.common.error.BusinessException;
import com.campushub.common.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginAttemptStoreTest {
    @Mock StringRedisTemplate redis;
    @InjectMocks LoginAttemptStore attempts;

    @Test
    void connectionFailureDuringIpCheckReturnsServiceUnavailable() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new RedisConnectionFailureException("unavailable"));
        assertThatThrownBy(() -> attempts.checkIp("192.0.2.1"))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(ErrorCode.AUTH_SERVICE_UNAVAILABLE);
    }

    @Test
    void timeoutClearingFailuresReturnsServiceUnavailable() {
        when(redis.delete(anyString())).thenThrow(new QueryTimeoutException("timeout"));
        assertThatThrownBy(() -> attempts.clearFailures("account"))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(ErrorCode.AUTH_SERVICE_UNAVAILABLE);
    }
}
