package com.campushub.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"notification", "total", "unreadCount"})
public record NotificationUpdate(NotificationItem notification, long total, long unreadCount) {}
