package com.example.demo.pushnotification.web;

import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.NotificationType;
import com.example.demo.pushnotification.domain.Payload;
import java.time.Instant;
import java.util.UUID;

/**
 * API view of a {@link CustomerNotification} — its id, {@link NotificationType kind}, polymorphic {@link Payload}
 * (serialized with its {@code kind} discriminator), timestamps and read flag.
 */
record NotificationView(UUID id, NotificationType type, Payload payload, Instant createdAt, Instant readAt,
        boolean read) {

    static NotificationView of(CustomerNotification notification) {
        return new NotificationView(notification.id(), notification.type(), notification.payload(),
                notification.createdAt(), notification.readAt(), notification.isRead());
    }
}
