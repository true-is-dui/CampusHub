package com.campushub.notification;

import java.time.Duration;
import java.time.Instant;
import com.campushub.user.AuthService;
import com.campushub.user.SessionRevoked;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.event.TransactionalEventListener;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

@Component
@Slf4j
public class NotificationStreams {
    private static final int MAX_PENDING = 64;
    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(20);
    private final ConcurrentHashMap<Long, Set<Connection>> connections = new ConcurrentHashMap<>();
    private final Sinks.Empty<Void> shutdown = Sinks.empty();
    private final NotificationFeed feed;
    private final AuthService sessions;
    private final ConcurrentHashMap<String, Set<Connection>> sessionConnections = new ConcurrentHashMap<>();
    private final Executor dispatcher;

    public NotificationStreams(NotificationFeed feed, AuthService sessions,
            @Qualifier("notificationDispatcher") Executor dispatcher) {
        this.feed = feed;
        this.sessions = sessions;
        this.dispatcher = dispatcher;
    }

    public Flux<ServerSentEvent<Object>> subscribe(Long userId, String sessionId) {
        return Flux.defer(() -> {
            var connection = new Connection(Sinks.many().unicast().onBackpressureBuffer(
                    new ArrayBlockingQueue<>(MAX_PENDING)), Sinks.empty());
            connections.compute(userId, (id, current) -> {
                var group = current == null ? ConcurrentHashMap.<Connection>newKeySet() : current;
                group.add(connection);
                return group;
            });
            sessionConnections.compute(sessionId, (id, current) -> {
                var group = current == null ? ConcurrentHashMap.<Connection>newKeySet() : current;
                group.add(connection);
                return group;
            });
            var heartbeat = Flux.interval(HEARTBEAT_INTERVAL)
                    .map(tick -> ServerSentEvent.builder().comment("heartbeat").build());
            return Mono.fromCallable(() -> sessions.requireActiveSession(sessionId, userId))
                    .flatMapMany(expiresAt -> {
                        var expiry = Mono.delay(Duration.between(Instant.now(), expiresAt)).then();
                        return connection.updates().asFlux()
                                .map(update -> ServerSentEvent.builder().event("notification.updated").data((Object) update).build())
                                .mergeWith(heartbeat)
                                .startWith(ServerSentEvent.builder().event("notification.ready").data((Object) true).build())
                                .takeUntilOther(Mono.firstWithSignal(expiry, connection.closed().asMono(), shutdown.asMono()));
                    })
                    .doFinally(signal -> {
                        sessionConnections.computeIfPresent(sessionId, (id, group) -> {
                            group.remove(connection);
                            return group.isEmpty() ? null : group;
                        });
                        connections.computeIfPresent(userId, (id, group) -> {
                            group.remove(connection);
                            return group.isEmpty() ? null : group;
                        });
                    });
        });
    }

    @TransactionalEventListener
    public void changed(NotificationChanged event) {
        var group = connections.get(event.receiverId());
        if (group == null) return;
        // 在入队时确定接收连接；之后建立的连接通过订阅就绪后的查询同步。
        var recipients = List.copyOf(group);
        try {
            dispatcher.execute(() -> deliver(event, recipients));
        } catch (RejectedExecutionException exception) {
            recipients.forEach(Connection::close);
        }
    }

    private void deliver(NotificationChanged event, List<Connection> recipients) {
        try {
            var update = feed.update(event.receiverId(), event.notificationId());
            if (update == null) return;
            for (var connection : recipients) {
                if (connection.updates().tryEmitNext(update).isFailure()) connection.close();
            }
        } catch (DataAccessException | TransactionException exception) {
            log.warn("Notification query failed: userId={}, notificationId={}",
                    event.receiverId(), event.notificationId(), exception);
            recipients.forEach(Connection::close);
        }
    }

    @EventListener
    public void revoked(SessionRevoked event) {
        var group = sessionConnections.get(event.sessionId());
        if (group != null) List.copyOf(group).forEach(Connection::close);
    }

    @EventListener(ContextClosedEvent.class)
    public void closeConnections() {
        shutdown.tryEmitEmpty();
    }

    private record Connection(Sinks.Many<NotificationUpdate> updates, Sinks.Empty<Void> closed) {
        void close() {
            closed.tryEmitEmpty();
        }
    }
}
