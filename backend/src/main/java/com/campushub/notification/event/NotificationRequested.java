package com.campushub.notification.event;

import com.campushub.common.BusinessType;
import com.campushub.notification.NotificationType;

/** 业务事务提交后需要保存的通知内容快照。 */
public record NotificationRequested(Long receiverId, NotificationType type, String title, String content,
                                    BusinessType businessType, Long businessId) {}
