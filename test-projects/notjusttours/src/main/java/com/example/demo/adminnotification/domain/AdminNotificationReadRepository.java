package com.example.demo.adminnotification.domain;

import java.util.Collection;
import java.util.UUID;

/** Persistence port for the {@link AdminNotificationRead} receipts — writing per-admin read state. */
public interface AdminNotificationReadRepository {

    /** Mark one notification read for an admin (idempotent — a second call is a no-op). */
    void markRead(UUID adminId, UUID notificationId);

    /** Mark a batch of notifications read for an admin (idempotent per id). */
    void markRead(UUID adminId, Collection<UUID> notificationIds);
}
