package com.campushub.notification.stream.impl;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.notification.event.NotificationChanged;
import com.campushub.notification.service.NotificationService;
import com.campushub.notification.stream.NotificationStreams;
import com.campushub.user.event.SessionRevoked;
import com.campushub.user.service.AuthService;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@Slf4j
public class NotificationStreamsImpl implements NotificationStreams {
    private static final int MAX_PENDING = 64;
    private final Object registry = new Object();
    private final Map<Long, Set<Connection>> users = new HashMap<>();
    private final Map<String, Set<Connection>> sessions = new HashMap<>();
    private boolean stopping;
    private final NotificationService notifications;
    private final AuthService auth;
    private final Executor dispatcher;
    private final Executor sender;

    public NotificationStreamsImpl(NotificationService notifications, AuthService auth,
            @Qualifier("notificationDispatcher") Executor dispatcher,
            @Qualifier("notificationSender") Executor sender) {
        this.notifications = notifications;
        this.auth = auth;
        this.dispatcher = dispatcher;
        this.sender = sender;
    }

    @Override
    public SseEmitter subscribe(Long userId, String sessionId) {
        var connection = new Connection(userId, sessionId);
        synchronized (registry) {
            if (stopping) throw new BusinessException(ErrorCode.AUTH_SERVICE_UNAVAILABLE);
            // 先登记待校验连接，使校验期间发生的撤销也能关闭它。
            sessions.computeIfAbsent(sessionId, id -> new HashSet<>()).add(connection);
        }
        try {
            Instant expiresAt = auth.requireActiveSession(sessionId, userId);
            long timeout = Duration.between(Instant.now(), expiresAt).toMillis();
            if (timeout <= 0) throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
            synchronized (registry) {
                var emitter = connection.initialize(timeout);
                users.computeIfAbsent(userId, id -> new HashSet<>()).add(connection);
                connection.offer(SseEmitter.event().name("notification.ready").data(true));
                return emitter;
            }
        } catch (RuntimeException exception) {
            connection.close();
            throw exception;
        }
    }

    SseEmitter createEmitter(long timeout) {
        return new SseEmitter(timeout);
    }

    @TransactionalEventListener
    public void changed(NotificationChanged event) {
        List<Connection> recipients;
        synchronized (registry) {
            recipients = List.copyOf(users.getOrDefault(event.receiverId(), Set.of()));
        }
        if (recipients.isEmpty()) return;
        try {
            dispatcher.execute(() -> {
                try {
                    var update = notifications.queryUpdate(event.receiverId(), event.notificationId());
                    if (update != null) recipients.forEach(connection -> connection.offer(
                            SseEmitter.event().name("notification.updated").data(update)));
                } catch (DataAccessException | TransactionException exception) {
                    log.warn("Notification query failed: userId={}, notificationId={}",
                            event.receiverId(), event.notificationId(), exception);
                    recipients.forEach(Connection::close);
                }
            });
        } catch (RejectedExecutionException exception) {
            recipients.forEach(Connection::close);
        }
    }

    @Scheduled(fixedDelay = 20_000)
    public void heartbeat() {
        List<Connection> online;
        synchronized (registry) {
            online = users.values().stream().flatMap(Set::stream).toList();
        }
        online.forEach(connection -> connection.offer(SseEmitter.event().comment("heartbeat")));
    }

    @EventListener
    public void revoked(SessionRevoked event) {
        List<Connection> affected;
        synchronized (registry) {
            affected = List.copyOf(sessions.getOrDefault(event.sessionId(), Set.of()));
        }
        affected.forEach(Connection::close);
    }

    @EventListener(ContextClosedEvent.class)
    public void closeConnections() {
        List<Connection> online;
        synchronized (registry) {
            stopping = true;
            online = sessions.values().stream().flatMap(Set::stream).toList();
        }
        online.forEach(Connection::close);
    }

    @RequiredArgsConstructor
    private final class Connection {
        private final Long userId;
        private final String sessionId;
        private final ArrayDeque<SseEmitter.SseEventBuilder> pending = new ArrayDeque<>();
        private SseEmitter emitter;
        private boolean closed;
        private boolean sending;

        synchronized SseEmitter initialize(long timeout) {
            if (closed) throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
            emitter = createEmitter(timeout);
            emitter.onCompletion(this::dispose);
            emitter.onTimeout(this::dispose);
            emitter.onError(error -> dispose());
            return emitter;
        }

        void offer(SseEmitter.SseEventBuilder event) {
            boolean overflow;
            boolean start = false;
            synchronized (this) {
                if (closed) return;
                overflow = pending.size() >= MAX_PENDING;
                if (!overflow) {
                    pending.add(event);
                    if (!sending) {
                        sending = true;
                        start = true;
                    }
                }
            }
            if (overflow) close();
            else if (start) schedule();
        }

        void close() {
            boolean start;
            synchronized (this) {
                if (closed) return;
                closed = true;
                pending.clear();
                start = emitter != null && !sending;
                if (start) sending = true;
            }
            remove();
            if (start) schedule();
        }

        void dispose() {
            synchronized (this) {
                closed = true;
                pending.clear();
            }
            remove();
        }

        private void remove() {
            synchronized (registry) {
                users.computeIfPresent(userId, (id, group) -> {
                    group.remove(this);
                    return group.isEmpty() ? null : group;
                });
                sessions.computeIfPresent(sessionId, (id, group) -> {
                    group.remove(this);
                    return group.isEmpty() ? null : group;
                });
            }
        }

        private void schedule() {
            try {
                sender.execute(this::drain);
            } catch (RejectedExecutionException exception) {
                dispose();
                emitter.complete();
            }
        }

        private void drain() {
            while (true) {
                SseEmitter.SseEventBuilder event;
                synchronized (this) {
                    event = closed ? null : pending.poll();
                    if (event == null && !closed) {
                        sending = false;
                        return;
                    }
                }
                if (event == null) {
                    emitter.complete();
                    return;
                }
                try {
                    emitter.send(event);
                } catch (IOException exception) {
                    // Servlet 容器负责网络异常后的响应结束。
                    dispose();
                    return;
                } catch (RuntimeException exception) {
                    dispose();
                    emitter.completeWithError(exception);
                    return;
                }
            }
        }
    }
}
