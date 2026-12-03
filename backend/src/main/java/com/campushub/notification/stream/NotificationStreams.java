package com.campushub.notification.stream;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface NotificationStreams {
    SseEmitter subscribe(Long userId, String sessionId);
}
