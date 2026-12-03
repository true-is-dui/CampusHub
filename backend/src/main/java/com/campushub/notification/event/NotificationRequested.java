package com.campushub.notification.event;

import com.campushub.common.enums.BusinessType;
import com.campushub.notification.enums.NotificationType;

/** 业务事务提交后需要保存的通知内容快照。 */
public record NotificationRequested(Long receiverId, NotificationType type, String title, String content,
                                    BusinessType businessType, Long businessId) {}
