package com.example.demo.pushnotification.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Raised when a {@link CustomerNotification} is created — carries the recipient ({@code recipientId}), the new
 * notification's {@code notificationId}, and its {@link NotificationType type} + {@link Payload payload}, so a listener
 * can act (push it over the customer's SSE stream, flag it for an email) without reloading the aggregate. Registered by
 * the aggregate in {@link CustomerNotification#create} and published by Spring Data when it is saved.
 */
public record CustomerNotificationCreated(UUID notificationId, UUID recipientId, NotificationType type,
        Payload payload, Instant occurredAt) {

    public CustomerNotificationCreated(UUID notificationId, UUID recipientId, NotificationType type, Payload payload) {
        this(notificationId, recipientId, type, payload, Instant.now());
    }
}
