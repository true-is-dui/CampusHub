package com.campushub.notification.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.common.enums.BusinessType;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.notification.dto.NotificationItem;
import com.campushub.notification.entity.NotificationRecord;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.enums.ReadStatus;
import com.campushub.notification.event.NotificationChanged;
import com.campushub.notification.event.NotificationRequested;
import com.campushub.notification.mapper.NotificationRecordMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link NotificationServiceImpl} 单元测试：mock mapper，验证创建、分页查询的 VO 映射、
 * 未读计数与标记已读的鉴权/幂等分支，不连数据库。
 */
@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private NotificationRecordMapper notificationRecordMapper;
    @Mock private ApplicationEventPublisher events;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    @Test
    void createNotice_publishesContentWithoutWritingBeforeCommit() {
        notificationService.createNotice(7L, NotificationType.PICKUP, "标题", "内容",
                BusinessType.PICKUP_REQUEST, 10L);

        ArgumentCaptor<NotificationRequested> captor = ArgumentCaptor.forClass(NotificationRequested.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new NotificationRequested(7L, NotificationType.PICKUP,
                "标题", "内容", BusinessType.PICKUP_REQUEST, 10L));
        verify(notificationRecordMapper, never()).insert(any(NotificationRecord.class));
    }

    @Test
    void queryMyNotices_mapsReadStatusToVo() {
        NotificationRecord unread = record(1L, false);
        NotificationRecord read = record(2L, true);
        Page<NotificationRecord> page = new Page<>(1, 20);
        page.setRecords(List.of(unread, read));
        page.setTotal(2);
        when(notificationRecordMapper.selectReceivedPage(any(), any())).thenReturn(page);

        PageResult<NotificationItem> result = notificationService.queryMyNotices(7L, new PageQuery());

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getList()).hasSize(2);
        assertThat(result.getList().get(0).getReadStatus()).isEqualTo(ReadStatus.UNREAD);
        assertThat(result.getList().get(1).getReadStatus()).isEqualTo(ReadStatus.READ);
    }

    @Test
    void countUnread_returnsMapperCount() {
        when(notificationRecordMapper.countUnread(any())).thenReturn(3L);

        assertThat(notificationService.countUnread(7L)).isEqualTo(3L);
    }

    @Test
    void markRead_success_updatesRecord() {
        NotificationRecord record = record(1L, false);
        when(notificationRecordMapper.selectById(1L)).thenReturn(record);
        when(notificationRecordMapper.markUnreadAsRead(1L)).thenReturn(1);

        notificationService.markRead(1L, 7L);

        verify(events).publishEvent(new NotificationChanged(7L, 1L));
    }

    @Test
    void markRead_notFound_throws404() {
        when(notificationRecordMapper.selectById(1L)).thenReturn(null);

        assertThatThrownBy(() -> notificationService.markRead(1L, 7L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void markRead_notReceiver_throws403() {
        when(notificationRecordMapper.selectById(1L)).thenReturn(record(1L, false));

        // 通知接收者是 7L，另一个用户 8L 无权操作。
        assertThatThrownBy(() -> notificationService.markRead(1L, 8L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ACCESS_DENIED);
        verify(events, never()).publishEvent(any(NotificationChanged.class));
    }

    @Test
    void markRead_alreadyRead_isIdempotent() {
        when(notificationRecordMapper.selectById(1L)).thenReturn(record(1L, true));

        notificationService.markRead(1L, 7L);

        verify(events, never()).publishEvent(any(NotificationChanged.class));
    }

    private NotificationRecord record(Long id, boolean read) {
        NotificationRecord r = new NotificationRecord();
        r.setId(id);
        r.setReceiverId(7L);
        r.setType(NotificationType.PICKUP);
        r.setTitle("标题");
        r.setContent("内容");
        r.setBusinessType(BusinessType.PICKUP_REQUEST);
        r.setBusinessId(10L);
        r.setIsRead(read);
        r.setCreatedAt(LocalDateTime.now());
        return r;
    }
}
