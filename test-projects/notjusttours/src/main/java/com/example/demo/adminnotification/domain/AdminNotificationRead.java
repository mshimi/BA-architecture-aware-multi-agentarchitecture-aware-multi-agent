package com.example.demo.adminnotification.domain;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A per-admin read receipt for a broadcast {@link AdminNotification}. Because an admin notification has no recipient,
 * "read" is tracked here: a row means the given admin has read the given notification. Unread, then, is a followed
 * notification with no receipt for that admin. Surrogate id + a unique {@code (admin_id, notification_id)} so a
 * receipt is written at most once (idempotent mark-read).
 */
@Entity
@Table(name = "admin_notification_reads",
        uniqueConstraints = @UniqueConstraint(name = "uq_admin_read", columnNames = {"admin_id", "notification_id"}),
        indexes = @Index(name = "idx_admin_reads_admin", columnList = "admin_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminNotificationRead {

    @Id
    private UUID id;

    @Column(name = "admin_id", nullable = false)
    private UUID adminId;

    @Column(name = "notification_id", nullable = false)
    private UUID notificationId;

    @Column(name = "read_at", nullable = false)
    private Instant readAt;

    private AdminNotificationRead(UUID adminId, UUID notificationId) {
        this.id = Ids.newId();
        this.adminId = adminId;
        this.notificationId = notificationId;
        this.readAt = Instant.now();
    }

    public static AdminNotificationRead of(UUID adminId, UUID notificationId) {
        return new AdminNotificationRead(adminId, notificationId);
    }

    public UUID adminId() {
        return adminId;
    }

    public UUID notificationId() {
        return notificationId;
    }

    public Instant readAt() {
        return readAt;
    }
}
