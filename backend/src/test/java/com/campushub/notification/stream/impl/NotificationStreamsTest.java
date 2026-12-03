package com.campushub.notification.stream.impl;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.notification.dto.NotificationUpdate;
import com.campushub.notification.event.NotificationChanged;
import com.campushub.notification.service.NotificationService;
import com.campushub.user.event.SessionRevoked;
import com.campushub.user.service.AuthService;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationStreamsTest {
    private final NotificationService notifications = mock(NotificationService.class);
    private final AuthService auth = mock(AuthService.class);
    private final java.util.ArrayList<SseEmitter> emitters = new java.util.ArrayList<>();

    @BeforeEach void setup() {
        when(auth.requireActiveSession(anyString(), anyLong())).thenReturn(Instant.now().plusSeconds(60));
    }

    private NotificationStreamsImpl streams(java.util.concurrent.Executor dispatcher, java.util.concurrent.Executor sender) {
        return new NotificationStreamsImpl(notifications, auth, dispatcher, sender) {
            @Override SseEmitter createEmitter(long timeout) {
                assertThat(timeout).isBetween(1L, 60_000L);
                var emitter = mock(SseEmitter.class);
                emitters.add(emitter);
                return emitter;
            }
        };
    }

    @Test void queriesOnceAndBroadcastsOnlyToTheReceiversTabs() throws Exception {
        var tasks = new ArrayDeque<Runnable>();
        var streams = streams(tasks::add, Runnable::run);
        var first = streams.subscribe(7L, "one");
        var second = streams.subscribe(7L, "two");
        var other = streams.subscribe(8L, "three");
        var update = new NotificationUpdate(null, 2, 1);
        when(notifications.queryUpdate(7L, 2L)).thenReturn(update);
        streams.changed(new NotificationChanged(7L, 2L));
        verifyNoInteractions(notifications);
        assertThat(tasks).hasSize(1);
        tasks.remove().run();
        verify(notifications).queryUpdate(7L, 2L);
        verifyNoMoreInteractions(notifications);
        for (var emitter : List.of(first, second)) {
            var events = ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
            verify(emitter, times(2)).send(events.capture());
            assertThat(events.getAllValues().get(0).build()).anyMatch(data -> Boolean.TRUE.equals(data.getData()));
            assertThat(events.getAllValues().get(1).build()).anyMatch(data -> data.getData() == update);
        }
        verify(other).send(any(SseEmitter.SseEventBuilder.class));
        verify(auth).requireActiveSession("one", 7L);
        verify(auth).requireActiveSession("two", 7L);
        verify(auth).requireActiveSession("three", 8L);
        streams.closeConnections();
    }

    @Test void aSlowWriterDoesNotBlockAnotherTabAndItsOverflowIsIsolated() throws Exception {
        var sender = Executors.newFixedThreadPool(2);
        var release = new CountDownLatch(1);
        var entered = new CountDownLatch(1);
        var streams = streams(Runnable::run, sender);
        try {
            var slow = streams.subscribe(7L, "one");
            var fast = streams.subscribe(7L, "two");
            verify(slow, timeout(1000)).send(any(SseEmitter.SseEventBuilder.class));
            verify(fast, timeout(1000)).send(any(SseEmitter.SseEventBuilder.class));
            doAnswer(call -> {
                entered.countDown();
                assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
                return null;
            }).when(slow).send(any(SseEmitter.SseEventBuilder.class));
            when(notifications.queryUpdate(anyLong(), anyLong())).thenReturn(new NotificationUpdate(null, 1, 1));
            streams.changed(new NotificationChanged(7L, 1L));
            assertThat(entered.await(1, TimeUnit.SECONDS)).isTrue();
            verify(fast, timeout(1000).times(2)).send(any(SseEmitter.SseEventBuilder.class));
            for (int i = 0; i < 70; i++) {
                streams.heartbeat();
                verify(fast, timeout(1000).times(i + 3)).send(any(SseEmitter.SseEventBuilder.class));
            }
            verify(slow, times(2)).send(any(SseEmitter.SseEventBuilder.class));
            verify(fast, never()).complete();
            release.countDown();
            verify(slow, timeout(1000)).complete();
            streams.changed(new NotificationChanged(7L, 2L));
            verify(fast, timeout(1000).times(73)).send(any(SseEmitter.SseEventBuilder.class));
        } finally {
            release.countDown();
            streams.closeConnections();
            sender.shutdown();
            assertThat(sender.awaitTermination(3, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test void conversionFailureEndsOnlyTheFailingResponse() throws Exception {
        var streams = streams(Runnable::run, Runnable::run);
        var bad = streams.subscribe(7L, "one");
        var good = streams.subscribe(7L, "two");
        var failure = new IllegalStateException("converter failed");
        doThrow(failure).when(bad).send(any(SseEmitter.SseEventBuilder.class));
        when(notifications.queryUpdate(anyLong(), anyLong())).thenReturn(new NotificationUpdate(null, 1, 1));
        assertThatCode(() -> streams.changed(new NotificationChanged(7L, 1L))).doesNotThrowAnyException();
        verify(bad).completeWithError(failure);
        verify(good, times(2)).send(any(SseEmitter.SseEventBuilder.class));
        streams.heartbeat();
        verify(bad, times(2)).send(any(SseEmitter.SseEventBuilder.class));
        verify(good, times(3)).send(any(SseEmitter.SseEventBuilder.class));
        streams.closeConnections();
    }

    @Test void networkFailureRemovesTheConnectionAndLeavesCompletionToTheContainer() throws Exception {
        var streams = streams(Runnable::run, Runnable::run);
        var emitter = streams.subscribe(7L, "one");
        doThrow(new IOException("disconnected")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));
        streams.heartbeat();
        streams.changed(new NotificationChanged(7L, 1L));
        verifyNoInteractions(notifications);
        verify(emitter, never()).completeWithError(any());
    }

    @Test void invalidSessionsFailSynchronouslyAndLeaveNoRegistration() {
        var streams = streams(Runnable::run, Runnable::run);
        when(auth.requireActiveSession("expired", 7L)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        assertThatThrownBy(() -> streams.subscribe(7L, "expired")).isInstanceOf(BusinessException.class);
        verify(auth).requireActiveSession("expired", 7L);
        assertThat(emitters).isEmpty();
        streams.changed(new NotificationChanged(7L, 1L));
        verifyNoInteractions(notifications);
    }

    @Test void revocationBetweenValidationAndRegistrationRejectsTheConnection() {
        var streams = streams(Runnable::run, Runnable::run);
        when(auth.requireActiveSession("one", 7L)).thenAnswer(call -> {
            streams.revoked(new SessionRevoked("one"));
            return Instant.now().plusSeconds(60);
        });
        assertThatThrownBy(() -> streams.subscribe(7L, "one")).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED);
        verify(auth).requireActiveSession("one", 7L);
        assertThat(emitters).isEmpty();
        streams.changed(new NotificationChanged(7L, 1L));
        verifyNoInteractions(notifications);
    }

    @Test void revocationClosesOnlyThatSessionAndShutdownClosesTheRest() {
        var streams = streams(Runnable::run, Runnable::run);
        var first = streams.subscribe(7L, "one");
        var second = streams.subscribe(7L, "one");
        var other = streams.subscribe(7L, "two");
        streams.revoked(new SessionRevoked("one"));
        verify(first).complete();
        verify(second).complete();
        verify(other, never()).complete();
        streams.closeConnections();
        verify(other).complete();
        streams.changed(new NotificationChanged(7L, 1L));
        verifyNoInteractions(notifications);
    }

    @Test void containerTimeoutAndCompletionRemoveConnections() {
        var streams = streams(Runnable::run, Runnable::run);
        var first = streams.subscribe(7L, "one");
        var second = streams.subscribe(7L, "two");
        var timeout = ArgumentCaptor.forClass(Runnable.class);
        var completion = ArgumentCaptor.forClass(Runnable.class);
        verify(first).onTimeout(timeout.capture());
        verify(second).onCompletion(completion.capture());
        timeout.getValue().run();
        completion.getValue().run();
        streams.changed(new NotificationChanged(7L, 1L));
        verifyNoInteractions(notifications);
    }

    @Test void dispatcherRejectionClosesRecipientsWithoutEscapingToBusinessCode() {
        var dispatcher = mock(java.util.concurrent.Executor.class);
        doThrow(new RejectedExecutionException()).when(dispatcher).execute(any());
        var streams = streams(dispatcher, Runnable::run);
        var emitter = streams.subscribe(7L, "one");
        assertThatCode(() -> streams.changed(new NotificationChanged(7L, 1L))).doesNotThrowAnyException();
        verify(emitter).complete();
        streams.changed(new NotificationChanged(7L, 2L));
        verify(dispatcher).execute(any());
        verifyNoInteractions(notifications);
    }
}
