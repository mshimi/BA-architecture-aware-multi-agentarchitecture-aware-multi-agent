package com.example.demo.adminnotification.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Raised when an {@link AdminNotification} is created — carries the notification's id, {@link AdminEventType type} and
 * {@link AdminPayload payload}, so a listener can push it live to the admins who follow that type without reloading
 * the aggregate. Registered by the aggregate in {@link AdminNotification#create} and published on save.
 */
public record AdminNotificationCreated(UUID notificationId, AdminEventType type, AdminPayload payload,
        UUID actorAdminId, Instant occurredAt) {

    public AdminNotificationCreated(UUID notificationId, AdminEventType type, AdminPayload payload, UUID actorAdminId) {
        this(notificationId, type, payload, actorAdminId, Instant.now());
    }
}
