package com.campushub.notification.stream;

import com.campushub.notification.dto.NotificationUpdate;
import com.campushub.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "通知")
@RestController
@RequestMapping("/users/me/notifications")
@RequiredArgsConstructor
public class NotificationStreamController {
    private final NotificationStreams streams;

    @GetMapping(value = "/stream", produces = "text/event-stream")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "订阅本人通知", description = "首个 notification.ready 事件的 data 为 true，客户端随后查询当前通知页；"
            + "notification.updated 推送单条通知及当前计数。连接随登录会话撤销或最终到期而结束。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
            description = "SSE 事件流；data 分别为布尔值 true 或 NotificationUpdate",
            content = @io.swagger.v3.oas.annotations.media.Content(mediaType = "text/event-stream",
                    schema = @Schema(oneOf = {Boolean.class, NotificationUpdate.class})))
    public ResponseEntity<SseEmitter> stream(
            @AuthenticationPrincipal CurrentUserContext me) {
        String sessionId = me.getSessionId();
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .header("X-Accel-Buffering", "no")
                .body(streams.subscribe(me.getCurrentUserId(), sessionId));
    }
}
