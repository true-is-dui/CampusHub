package com.campushub.notification.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.common.enums.BusinessType;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.notification.dto.NotificationItem;
import com.campushub.notification.dto.NotificationUpdate;
import com.campushub.notification.entity.NotificationRecord;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.event.NotificationChanged;
import com.campushub.notification.event.NotificationRequested;
import com.campushub.notification.mapper.NotificationRecordMapper;
import com.campushub.notification.service.NotificationService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 发布提交后通知事件，并提供通知查询与已读操作。 */
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRecordMapper notificationRecordMapper;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void createNotice(Long receiverId, NotificationType type, String title, String content,
                             BusinessType businessType, Long businessId) {
        events.publishEvent(new NotificationRequested(receiverId, type, title, content, businessType, businessId));
    }

    @Override
    public PageResult<NotificationItem> queryMyNotices(Long userId, PageQuery pageQuery) {
        Page<NotificationRecord> page = notificationRecordMapper.selectReceivedPage(pageQuery.toMpPage(), userId);
        List<NotificationItem> list = page.getRecords().stream()
                .map(NotificationItem::from)
                .toList();
        return PageResult.of(page, list);
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationUpdate queryUpdate(Long userId, Long notificationId) {
        var record = notificationRecordMapper.selectById(notificationId);
        if (record == null || !record.getReceiverId().equals(userId)) return null;
        return new NotificationUpdate(NotificationItem.from(record),
                notificationRecordMapper.countReceived(userId), notificationRecordMapper.countUnread(userId));
    }

    @Override
    public long countUnread(Long userId) {
        return notificationRecordMapper.countUnread(userId);
    }

    @Override
    @Transactional
    public void markRead(Long notificationId, Long userId) {
        NotificationRecord record = notificationRecordMapper.selectById(notificationId);
        if (record == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "通知不存在");
        }
        if (!record.getReceiverId().equals(userId)) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
        // 已读则幂等返回，不再写库。
        if (Boolean.TRUE.equals(record.getIsRead())) {
            return;
        }
        record.markRead();
        notificationRecordMapper.updateById(record);
        events.publishEvent(new NotificationChanged(userId, notificationId));
    }
}
