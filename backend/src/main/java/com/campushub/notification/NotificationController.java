package com.campushub.notification;

import com.campushub.common.CurrentUserContext;
import com.campushub.common.PageQuery;
import com.campushub.common.PageResult;
import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "通知")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationStreams streams;
    private final com.campushub.user.AuthService sessions;

    @GetMapping(value = "/me/notifications/stream", produces = "text/event-stream")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "订阅本人通知", description = "首个 notification.ready 事件的 data 为 true，客户端随后查询当前通知页；"
            + "notification.updated 推送单条通知及当前计数。连接随登录会话撤销或最终到期而结束。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
            description = "SSE 事件流；data 分别为布尔值 true 或 NotificationUpdate",
            content = @io.swagger.v3.oas.annotations.media.Content(mediaType = "text/event-stream",
                    schema = @Schema(oneOf = {Boolean.class, NotificationUpdate.class})))
    public ResponseEntity<Flux<ServerSentEvent<Object>>> stream(
            @AuthenticationPrincipal(expression = "@currentUserIdentity.fromJwt(#this)") CurrentUserContext me,
            @Parameter(hidden = true) JwtAuthenticationToken authentication) {
        var token = authentication.getToken();
        String sessionId = token.getClaimAsString("sid");
        sessions.requireActiveSession(sessionId, me.getCurrentUserId());
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .header("X-Accel-Buffering", "no")
                .body(streams.subscribe(me.getCurrentUserId(), sessionId));
    }

    /**
     * 查询当前用户的站内通知列表（分页，按创建时间倒序）。
     */
    @GetMapping("/me/notifications")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人通知")
    public ApiResponse<PageResult<NotificationItem>> myNotifications(
            @AuthenticationPrincipal(expression = "@currentUserIdentity.fromJwt(#this)") CurrentUserContext me,
            @Valid PageQuery pageQuery,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                notificationService.queryMyNotices(me.getCurrentUserId(), pageQuery),
                RequestIdFilter.requestId(httpRequest));
    }

    /** 查询当前用户的未读通知数量。 */
    @GetMapping("/me/notifications/unread-count")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询未读通知数量")
    public ApiResponse<UnreadCountResponse> unreadCount(
            @AuthenticationPrincipal(expression = "@currentUserIdentity.fromJwt(#this)") CurrentUserContext me,
            HttpServletRequest httpRequest) {
        long count = notificationService.countUnread(me.getCurrentUserId());
        return ApiResponse.ok(new UnreadCountResponse(count), RequestIdFilter.requestId(httpRequest));
    }

    /** 将指定通知标记为已读（仅接收者本人可操作）。 */
    @PostMapping("/me/notifications/{notificationId}/read")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "标记指定通知已读")
    public ApiResponse<Void> markNotificationRead(
            @AuthenticationPrincipal(expression = "@currentUserIdentity.fromJwt(#this)") CurrentUserContext me,
            @PathVariable @Positive
            @Parameter(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")) Long notificationId,
            HttpServletRequest httpRequest) {
        notificationService.markRead(notificationId, me.getCurrentUserId());
        return ApiResponse.ok(RequestIdFilter.requestId(httpRequest));
    }
}
