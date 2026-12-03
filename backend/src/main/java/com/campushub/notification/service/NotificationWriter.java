package com.campushub.notification.service;

import com.campushub.notification.event.NotificationRequested;

public interface NotificationWriter {
    void write(NotificationRequested notice);
}
