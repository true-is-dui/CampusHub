package com.campushub.notification;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.TransactionException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@Slf4j
public class NotificationStreams {
    private static final int MAX_PENDING = 64;
    private final Set<Connection> connections = ConcurrentHashMap.newKeySet();
    private final NotificationFeed feed;
    private final Executor sender;

    public NotificationStreams(NotificationFeed feed, @Qualifier("notificationSender") Executor sender) {
        this.feed = feed;
        this.sender = sender;
    }

    public SseEmitter subscribe(Long userId, Instant expiresAt) {
        long lifetime = Math.max(1, Duration.between(Instant.now(), expiresAt).toMillis());
        var connection = new Connection(userId, expiresAt, new SseEmitter(lifetime));
        connection.emitter.onCompletion(connection::remove);
        connection.emitter.onTimeout(() -> {
            connection.remove();
            connection.emitter.complete();
        });
        connection.emitter.onError(error -> connection.remove());
        // 先排入快照，再开放变更接收，保证同一连接的首个事件为快照。
        synchronized (connection) {
            connection.pending.add(() -> connection.emitter.send(SseEmitter.event()
                    .name("notification.snapshot").data(feed.snapshot(userId))));
            connections.add(connection);
        }
        connection.start();
        return connection.emitter;
    }

    @TransactionalEventListener
    public void changed(NotificationChanged event) {
        for (var connection : connections) {
            if (!connection.userId.equals(event.receiverId())) continue;
            connection.enqueue(() -> {
                var update = feed.update(event.receiverId(), event.notificationId());
                if (update != null) connection.emitter.send(SseEmitter.event()
                        .name("notification.updated").data(update));
            });
        }
    }

    @Scheduled(fixedDelay = 20000)
    public void heartbeat() {
        for (var connection : connections) {
            connection.enqueue(() -> connection.emitter.send(SseEmitter.event().comment("heartbeat")));
        }
    }

    @EventListener(ContextClosedEvent.class)
    public void closeConnections() {
        for (var connection : connections) {
            connection.remove();
            connection.emitter.complete();
        }
    }

    @FunctionalInterface
    private interface Send {
        void run() throws IOException;
    }

    private final class Connection {
        final Long userId;
        final Instant expiresAt;
        final SseEmitter emitter;
        final ArrayDeque<Send> pending = new ArrayDeque<>();
        boolean running;
        boolean closed;
        boolean overflow;

        Connection(Long userId, Instant expiresAt, SseEmitter emitter) {
            this.userId = userId;
            this.expiresAt = expiresAt;
            this.emitter = emitter;
        }

        void enqueue(Send event) {
            synchronized (this) {
                if (closed || overflow) return;
                if (pending.size() >= MAX_PENDING) {
                    overflow = true;
                    pending.clear();
                    connections.remove(this);
                } else {
                    pending.add(event);
                }
            }
            start();
        }

        void start() {
            synchronized (this) {
                if (closed || running) return;
                running = true;
            }
            try {
                sender.execute(this::drain);
            } catch (RejectedExecutionException exception) {
                remove();
                emitter.complete();
            }
        }

        void drain() {
            try {
                while (true) {
                    Send event;
                    synchronized (this) {
                        if (closed) return;
                        if (overflow || !Instant.now().isBefore(expiresAt)) break;
                        event = pending.poll();
                        if (event == null) {
                            running = false;
                            return;
                        }
                    }
                    event.run();
                }
                remove();
                emitter.complete();
            } catch (IOException | IllegalStateException exception) {
                // 网络写入异常由 Servlet 容器完成响应，此处只释放连接登记。
                remove();
            } catch (DataAccessException | TransactionException exception) {
                log.warn("Notification stream query failed: userId={}", userId, exception);
                remove();
                emitter.complete();
            }
        }

        synchronized void remove() {
            closed = true;
            pending.clear();
            connections.remove(this);
        }
    }
}
