package com.campushub.notification;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
public class NotificationFeed {
    private final NotificationRecordMapper notifications;

    public NotificationSnapshot snapshot(Long userId) {
        var page = notifications.selectReceivedPage(new Page<>(1, 10), userId);
        return new NotificationSnapshot(page.getRecords().stream().map(NotificationItem::from).toList(),
                page.getTotal(), notifications.countUnread(userId));
    }

    public NotificationUpdate update(Long userId, Long notificationId) {
        var record = notifications.selectById(notificationId);
        if (record == null || !record.getReceiverId().equals(userId)) return null;
        return new NotificationUpdate(NotificationItem.from(record),
                notifications.countReceived(userId), notifications.countUnread(userId));
    }
}
