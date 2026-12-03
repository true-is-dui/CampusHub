package com.campushub.notification.service.impl;

import com.campushub.common.enums.BusinessType;
import com.campushub.notification.entity.NotificationRecord;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.event.NotificationRequested;
import com.campushub.notification.mapper.NotificationRecordMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificationWriterTest {
    @Mock NotificationRecordMapper notifications;
    @Mock org.springframework.context.ApplicationEventPublisher events;
    @InjectMocks NotificationWriterImpl writer;

    @Test
    void persistsRequestedContentAsUnread() {
        writer.write(new NotificationRequested(7L, NotificationType.PICKUP, "标题", "内容",
                BusinessType.PICKUP_REQUEST, 10L));
        var captor = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(notifications).insert(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getReceiverId()).isEqualTo(7L);
        assertThat(saved.getType()).isEqualTo(NotificationType.PICKUP);
        assertThat(saved.getTitle()).isEqualTo("标题");
        assertThat(saved.getContent()).isEqualTo("内容");
        assertThat(saved.getBusinessType()).isEqualTo(BusinessType.PICKUP_REQUEST);
        assertThat(saved.getBusinessId()).isEqualTo(10L);
        assertThat(saved.getIsRead()).isFalse();
    }
}
