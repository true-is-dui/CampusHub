package com.campushub.notification.event;

import com.campushub.notification.service.NotificationWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {
    private final NotificationWriter writer;

    @Async("postCommitExecutor")
    @TransactionalEventListener
    public void onNotificationRequested(NotificationRequested notice) {
        try {
            writer.write(notice);
        } catch (DataAccessException | TransactionException exception) {
            log.warn("Notification persistence failed: receiverId={}, type={}, businessId={}",
                    notice.receiverId(), notice.type(), notice.businessId(), exception);
        }
    }
}
