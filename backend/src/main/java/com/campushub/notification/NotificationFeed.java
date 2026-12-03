package com.campushub.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationFeed {
    private final NotificationRecordMapper notifications;

    @Transactional(readOnly = true)
    public NotificationUpdate update(Long userId, Long notificationId) {
        var record = notifications.selectById(notificationId);
        if (record == null || !record.getReceiverId().equals(userId)) return null;
        return new NotificationUpdate(NotificationItem.from(record),
                notifications.countReceived(userId), notifications.countUnread(userId));
    }
}
