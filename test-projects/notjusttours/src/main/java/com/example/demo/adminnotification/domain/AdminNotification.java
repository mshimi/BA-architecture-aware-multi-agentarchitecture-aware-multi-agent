package com.example.demo.adminnotification.domain;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * A broadcast admin notification — the persisted record of one piece of platform activity, shown to every admin who
 * follows its {@link AdminEventType}. Unlike a customer notification it has <strong>no recipient</strong>: it is
 * created once per event; who sees it is resolved per-admin from their {@link AdminSubscription}, and per-admin read
 * state lives in {@link AdminNotificationRead} (the receipts). When an admin's own action caused it (a reply to a
 * customer), {@code actorAdminId} names them so the feed skips <em>that</em> admin — they don't get notified about
 * their own message, only their colleagues do. A small aggregate: created once, never mutated.
 */
@Entity
@Table(name = "admin_notifications", indexes = {
        @Index(name = "idx_admin_notifications_type_created", columnList = "type, created_at"),
        @Index(name = "idx_admin_notifications_created", columnList = "created_at")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminNotification extends AbstractAggregateRoot<AdminNotification> {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private AdminEventType type;

    /** The kind-specific detail, stored as a JSON document (polymorphic — see {@link AdminPayload}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload")
    private AdminPayload payload;

    /** The admin whose action raised this, if any — excluded from the feed so they aren't told about their own message. */
    @Column(name = "actor_admin_id")
    private UUID actorAdminId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    private AdminNotification(AdminEventType type, AdminPayload payload, UUID actorAdminId) {
        this.id = Ids.newId();
        this.type = type;
        this.payload = payload;
        this.actorAdminId = actorAdminId;
        this.createdAt = Instant.now();
    }

    /**
     * Raise a broadcast admin notification — registers {@link AdminNotificationCreated}, published on save.
     * {@code actorAdminId} is the admin who caused it ({@code null} for a customer action), excluded from delivery.
     */
    public static AdminNotification create(AdminEventType type, AdminPayload payload, UUID actorAdminId) {
        AdminNotification notification = new AdminNotification(type, payload, actorAdminId);
        notification.registerEvent(new AdminNotificationCreated(notification.id, type, payload, actorAdminId));
        return notification;
    }

    public UUID id() {
        return id;
    }

    public AdminEventType type() {
        return type;
    }

    public AdminPayload payload() {
        return payload;
    }

    public UUID actorAdminId() {
        return actorAdminId;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
