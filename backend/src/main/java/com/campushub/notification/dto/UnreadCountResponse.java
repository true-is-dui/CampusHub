package com.campushub.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 当前用户的未读通知数量。
 */
@Getter
@RequiredArgsConstructor
@Schema(requiredProperties = {"unreadCount"})
public class UnreadCountResponse {

    /** 未读通知数量（≥0）。 */
    private final Long unreadCount;
}
