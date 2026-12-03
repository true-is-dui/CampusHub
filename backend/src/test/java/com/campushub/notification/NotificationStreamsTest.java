package com.campushub.notification;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationStreamsTest {
    @Test void sendsSnapshotBeforeChangesAndQueriesOnlyOnTheSender() {
        var feed = mock(NotificationFeed.class);
        var tasks = new ArrayDeque<Runnable>();
        var streams = new NotificationStreams(feed, tasks::add);
        when(feed.snapshot(7L)).thenReturn(new NotificationSnapshot(List.of(), 0, 0));
        streams.subscribe(7L, Instant.now().plusSeconds(60));
        streams.changed(new NotificationChanged(8L, 1L));
        streams.changed(new NotificationChanged(7L, 2L));
        verifyNoInteractions(feed);
        assertThat(tasks).hasSize(1);
        tasks.remove().run();
        var order = inOrder(feed);
        order.verify(feed).snapshot(7L);
        order.verify(feed).update(7L, 2L);
        verifyNoMoreInteractions(feed);
    }

    @Test void overflowingAConnectionDiscardsItsQueueAndStopsReceivingEvents() {
        var feed = mock(NotificationFeed.class);
        var tasks = new ArrayDeque<Runnable>();
        var streams = new NotificationStreams(feed, tasks::add);
        streams.subscribe(7L, Instant.now().plusSeconds(60));
        for (long id = 1; id <= 70; id++) streams.changed(new NotificationChanged(7L, id));
        tasks.remove().run();
        streams.heartbeat();
        assertThat(tasks).isEmpty();
        verifyNoInteractions(feed);
    }

    @Test void anExpiredConnectionDoesNotSendOrRemainRegistered() {
        var feed = mock(NotificationFeed.class);
        var tasks = new ArrayDeque<Runnable>();
        var streams = new NotificationStreams(feed, tasks::add);
        streams.subscribe(7L, Instant.now().minusSeconds(1));
        tasks.remove().run();
        streams.changed(new NotificationChanged(7L, 1L));
        assertThat(tasks).isEmpty();
        verifyNoInteractions(feed);
    }

    @Test void senderSaturationDoesNotEscapeToTheBusinessCaller() {
        var feed = mock(NotificationFeed.class);
        var sender = mock(java.util.concurrent.Executor.class);
        doThrow(new RejectedExecutionException()).when(sender).execute(any());
        var streams = new NotificationStreams(feed, sender);
        assertThatCode(() -> streams.subscribe(7L, Instant.now().plusSeconds(60))).doesNotThrowAnyException();
        streams.changed(new NotificationChanged(7L, 1L));
        verify(sender, times(1)).execute(any());
        verifyNoInteractions(feed);
    }
}
