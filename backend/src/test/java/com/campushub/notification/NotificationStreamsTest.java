package com.campushub.notification;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Subscription;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.BaseSubscriber;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationStreamsTest {
    private com.campushub.user.AuthService sessions() {
        var sessions = mock(com.campushub.user.AuthService.class);
        when(sessions.requireActiveSession(anyString(), anyLong())).thenAnswer(call ->
                Instant.now().plusSeconds(60));
        return sessions;
    }
    @Test void queriesOncePerRecipientAndBroadcastsToAllTheirTabs() {
        var feed = mock(NotificationFeed.class);
        var tasks = new ArrayDeque<Runnable>();
        var streams = new NotificationStreams(feed, sessions(), tasks::add);
        var first = new ArrayList<ServerSentEvent<Object>>();
        var second = new ArrayList<ServerSentEvent<Object>>();
        var other = new ArrayList<ServerSentEvent<Object>>();
        var a = streams.subscribe(7L, "session").subscribe(first::add);
        var b = streams.subscribe(7L, "session").subscribe(second::add);
        var c = streams.subscribe(8L, "session").subscribe(other::add);
        try {
            var update = new NotificationUpdate(null, 1, 1);
            when(feed.update(7L, 2L)).thenReturn(update);
            streams.changed(new NotificationChanged(7L, 2L));
            verifyNoInteractions(feed);
            assertThat(tasks).hasSize(1);
            tasks.remove().run();
            verify(feed).update(7L, 2L);
            verifyNoMoreInteractions(feed);
            assertThat(first).extracting(ServerSentEvent::event)
                    .containsExactly("notification.ready", "notification.updated");
            assertThat(first.get(1).data()).isSameAs(update);
            assertThat(second.get(1).data()).isSameAs(update);
            assertThat(other).hasSize(1);
        } finally {
            a.dispose(); b.dispose(); c.dispose();
        }
        streams.changed(new NotificationChanged(7L, 3L));
        assertThat(tasks).isEmpty();
    }

    @Test void overflowingASlowConnectionClosesItWithoutAffectingAFastTab() {
        var feed = mock(NotificationFeed.class);
        when(feed.update(anyLong(), anyLong())).thenReturn(new NotificationUpdate(null, 1, 1));
        var streams = new NotificationStreams(feed, sessions(), Runnable::run);
        var closed = new AtomicBoolean();
        var slow = new BaseSubscriber<ServerSentEvent<Object>>() {
            @Override protected void hookOnSubscribe(Subscription subscription) { request(1); }
            @Override protected void hookOnComplete() { closed.set(true); }
        };
        streams.subscribe(7L, "session").subscribe(slow);
        var received = new ArrayList<ServerSentEvent<Object>>();
        var fast = streams.subscribe(7L, "session").subscribe(received::add);
        try {
            for (long id = 1; id <= 400; id++) streams.changed(new NotificationChanged(7L, id));
            assertThat(closed).isTrue();
            assertThat(received).hasSize(401);
        } finally {
            slow.dispose(); fast.dispose();
        }
        clearInvocations(feed);
        streams.changed(new NotificationChanged(7L, 401L));
        verifyNoInteractions(feed);
    }

    @Test void aRevokedSessionCannotSubscribe() {
        var feed = mock(NotificationFeed.class);
        var sessionStore = sessions();
        when(sessionStore.requireActiveSession("revoked", 7L)).thenThrow(new com.campushub.common.error.BusinessException(com.campushub.common.error.ErrorCode.AUTHENTICATION_REQUIRED));
        var rejected = new NotificationStreams(feed, sessionStore, Runnable::run);
        assertThatThrownBy(() -> rejected.subscribe(7L, "revoked").collectList().block()).isInstanceOf(com.campushub.common.error.BusinessException.class);
        rejected.changed(new NotificationChanged(7L, 1L));
        verifyNoInteractions(feed);
    }

    @Test void dispatcherSaturationClosesConnectionsWithoutEscapingToTheBusinessCaller() {
        var feed = mock(NotificationFeed.class);
        var sender = mock(java.util.concurrent.Executor.class);
        doThrow(new RejectedExecutionException()).when(sender).execute(any());
        var streams = new NotificationStreams(feed, sessions(), sender);
        var closed = new AtomicBoolean();
        streams.subscribe(7L, "session").subscribe(event -> {}, error -> fail(error),
                () -> closed.set(true));
        assertThatCode(() -> streams.changed(new NotificationChanged(7L, 1L))).doesNotThrowAnyException();
        assertThat(closed).isTrue();
        streams.changed(new NotificationChanged(7L, 2L));
        verify(sender).execute(any());
        verifyNoInteractions(feed);
    }

    @Test void revocationDuringRegistrationClosesTheConnection() {
        var feed = mock(NotificationFeed.class);
        var sessionStore = sessions();
        var streams = new NotificationStreams(feed, sessionStore, Runnable::run);
        when(sessionStore.requireActiveSession("session", 7L)).thenAnswer(call -> {
            streams.revoked(new com.campushub.user.SessionRevoked("session"));
            return Instant.now().plusSeconds(60);
        });
        assertThat(streams.subscribe(7L, "session").collectList().block()).isEmpty();
        streams.changed(new NotificationChanged(7L, 1L));
        verifyNoInteractions(feed);
    }

    @Test void revocationClosesOnlyConnectionsOfThatSession() {
        var streams = new NotificationStreams(mock(NotificationFeed.class), sessions(), Runnable::run);
        var closed = new java.util.concurrent.atomic.AtomicInteger();
        var otherClosed = new AtomicBoolean();
        streams.subscribe(7L, "one").subscribe(event -> {}, error -> fail(error), closed::incrementAndGet);
        streams.subscribe(7L, "one").subscribe(event -> {}, error -> fail(error), closed::incrementAndGet);
        var other = streams.subscribe(7L, "two").subscribe(event -> {}, error -> fail(error), () -> otherClosed.set(true));
        try {
            streams.revoked(new com.campushub.user.SessionRevoked("one"));
            assertThat(closed).hasValue(2);
            assertThat(otherClosed).isFalse();
        } finally { other.dispose(); }
    }

    @Test void shutdownClosesAllStreams() {
        var streams = new NotificationStreams(mock(NotificationFeed.class), sessions(), Runnable::run);
        var closed = new AtomicBoolean();
        streams.subscribe(7L, "session").subscribe(event -> {}, error -> fail(error),
                () -> closed.set(true));
        streams.closeConnections();
        assertThat(closed).isTrue();
    }
}
