package com.campushub.notification.event;

import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.service.NotificationWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionSystemException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class NotificationEventListenerTest {
    @Mock NotificationWriter writer;
    @InjectMocks NotificationEventListener listener;
    private final NotificationRequested notice = new NotificationRequested(7L, NotificationType.SYSTEM,
            "标题", "内容", null, null);

    @Test
    void persistenceFailureDoesNotEscapeListener() {
        doThrow(new DataIntegrityViolationException("insert failed")).when(writer).write(notice);
        assertThatCode(() -> listener.onNotificationRequested(notice)).doesNotThrowAnyException();
    }

    @Test
    void commitFailureDoesNotEscapeListener() {
        doThrow(new TransactionSystemException("commit failed")).when(writer).write(notice);
        assertThatCode(() -> listener.onNotificationRequested(notice)).doesNotThrowAnyException();
    }
}
