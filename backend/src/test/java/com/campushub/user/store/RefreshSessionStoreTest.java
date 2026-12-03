package com.campushub.user.store;

import com.campushub.common.error.BusinessException;
import com.campushub.common.error.ErrorCode;
import com.campushub.user.event.SessionRevoked;
import com.campushub.user.session.RefreshCredential;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RefreshSessionStoreTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final RefreshSessionStore sessions = new RefreshSessionStore(redis, events);
    private final RefreshCredential credential = RefreshCredential.create();

    private void result(String value) {
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<String>>any(),
                anyList(), any(Object[].class))).thenReturn(value);
    }

    @Test void validationReplayPublishesRevocationBeforeRejectingTheCredential() {
        result("REVOKED");
        assertThatThrownBy(() -> sessions.validate(credential)).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED);
        verify(events).publishEvent(new SessionRevoked(credential.sessionId()));
    }

    @Test void rotationReplayPublishesRevocationBeforeRejectingTheCredential() {
        result("REVOKED");
        assertThatThrownBy(() -> sessions.rotate(credential, RefreshCredential.next(credential.sessionId())))
                .isInstanceOf(BusinessException.class);
        verify(events).publishEvent(new SessionRevoked(credential.sessionId()));
    }

    @Test void logoutPublishesOnlyWhenRedisReportsARevocation() {
        result(null);
        sessions.revoke(credential);
        verifyNoInteractions(events);
        result("REVOKED");
        sessions.revoke(credential);
        verify(events).publishEvent(new SessionRevoked(credential.sessionId()));
    }

    @Test void anUnknownCredentialDoesNotPublishRevocation() {
        result(null);
        assertThatThrownBy(() -> sessions.validate(credential)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(events);
    }

    @Test void redisFailureDoesNotPublishRevocation() {
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<String>>any(),
                anyList(), any(Object[].class))).thenThrow(new RedisConnectionFailureException("offline"));
        assertThatThrownBy(() -> sessions.revoke(credential)).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(ErrorCode.AUTH_SERVICE_UNAVAILABLE);
        verifyNoInteractions(events);
    }
}
