package com.campushub.notification.service.impl;

import com.campushub.notification.entity.NotificationRecord;
import com.campushub.notification.event.NotificationChanged;
import com.campushub.notification.event.NotificationRequested;
import com.campushub.notification.mapper.NotificationRecordMapper;
import com.campushub.notification.service.NotificationWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 通知写入使用独立事务，事务提交也属于本次写入的失败边界。 */
@Service
@RequiredArgsConstructor
public class NotificationWriterImpl implements NotificationWriter {
    private final NotificationRecordMapper notifications;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void write(NotificationRequested notice) {
        var record = new NotificationRecord();
        record.setReceiverId(notice.receiverId());
        record.setType(notice.type());
        record.setTitle(notice.title());
        record.setContent(notice.content());
        record.setBusinessType(notice.businessType());
        record.setBusinessId(notice.businessId());
        record.setIsRead(false);
        notifications.insert(record);
        events.publishEvent(new NotificationChanged(record.getReceiverId(), record.getId()));
    }
}
