package com.example.demo.adminnotification.web;

import com.example.demo.adminnotification.application.AdminFeedItem;
import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminPayload;
import java.time.Instant;
import java.util.UUID;

/**
 * API view of one admin-feed notification — its id, {@link AdminEventType kind}, polymorphic {@link AdminPayload}
 * (serialized with its {@code kind} discriminator), created time, and whether the requesting admin has read it.
 */
record AdminNotificationView(UUID id, AdminEventType type, AdminPayload payload, Instant createdAt, boolean read) {

    static AdminNotificationView of(AdminFeedItem item) {
        return new AdminNotificationView(item.notification().id(), item.notification().type(),
                item.notification().payload(), item.notification().createdAt(), item.read());
    }
}
