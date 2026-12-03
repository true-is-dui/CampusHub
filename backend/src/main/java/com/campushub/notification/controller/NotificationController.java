package com.campushub.notification.controller;

import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import com.campushub.notification.dto.NotificationItem;
import com.campushub.notification.dto.UnreadCountResponse;
import com.campushub.notification.service.NotificationService;
import com.campushub.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    /**
     * 查询当前用户的站内通知列表（分页，按创建时间倒序）。
     */
    @GetMapping("/me/notifications")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人通知")
    public ApiResponse<PageResult<NotificationItem>> myNotifications(
            @AuthenticationPrincipal CurrentUserContext me,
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
            @AuthenticationPrincipal CurrentUserContext me,
            HttpServletRequest httpRequest) {
        long count = notificationService.countUnread(me.getCurrentUserId());
        return ApiResponse.ok(new UnreadCountResponse(count), RequestIdFilter.requestId(httpRequest));
    }

    /** 将指定通知标记为已读（仅接收者本人可操作）。 */
    @PostMapping("/me/notifications/{notificationId}/read")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "标记指定通知已读")
    public ApiResponse<Void> markNotificationRead(
            @AuthenticationPrincipal CurrentUserContext me,
            @PathVariable @Positive
            @Parameter(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")) Long notificationId,
            HttpServletRequest httpRequest) {
        notificationService.markRead(notificationId, me.getCurrentUserId());
        return ApiResponse.ok(RequestIdFilter.requestId(httpRequest));
    }
}
