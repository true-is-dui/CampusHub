package com.campushub.notification;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"list", "total", "unreadCount"})
public record NotificationSnapshot(List<NotificationItem> list, long total, long unreadCount) {}
