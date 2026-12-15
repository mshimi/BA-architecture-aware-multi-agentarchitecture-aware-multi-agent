package com.example.demo.pushnotification.domain;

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
 * A notification delivered to a customer — the persisted, in-app record behind the notification centre, and the durable
 * counterpart to the ephemeral {@code PushNotificationController} SSE stream. One row per recipient per message: it
 * records who it is for ({@code recipientId}), its {@link NotificationType kind}, and its read state ({@code readAt},
 * {@code null} while unread).
 *
 * <p>A small aggregate: it records a fact that already happened elsewhere, so it is created once and only ever flipped
 * to read — its sole behaviour is {@link #markRead()}.
 */
@Entity
@Table(name = "customer_notifications", indexes = {
        @Index(name = "idx_customer_notifications_recipient", columnList = "recipient_id, created_at"),
        @Index(name = "idx_customer_notifications_unread", columnList = "recipient_id, read_at")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerNotification extends AbstractAggregateRoot<CustomerNotification> {

    @Id
    private UUID id;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    /** The recipient's email for the email-notification flow; {@code null} when it is not known. */
    @Column(name = "customer_email")
    private String customerEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private NotificationType type;

    /** The kind-specific detail, stored as a JSON document (polymorphic — see {@link Payload}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload")
    private Payload payload;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** When the customer read it; {@code null} while unread. */
    @Column(name = "read_at")
    private Instant readAt;


    @Column(name = "hidden_at")
    private Instant hiddenAt;

    @Column(name = "needs_email_notification", nullable = false)
    private Boolean needsEmailNotification = false ;

    @Column(name = "notified_by_email_at")
    private Instant notifiedByEmailAt;

    private CustomerNotification(UUID recipientId, String customerEmail, NotificationType type, Payload payload) {
        this.id = Ids.newId();
        this.recipientId = recipientId;
        this.customerEmail = customerEmail;
        this.type = type;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    /**
     * Raise a notification for a customer — unread, stamped now; registers {@link CustomerNotificationCreated}.
     * {@code customerEmail} may be {@code null} when the recipient's address is not known.
     */
    public static CustomerNotification create(UUID recipientId, String customerEmail, NotificationType type,
            Payload payload) {
        CustomerNotification notification = new CustomerNotification(recipientId, customerEmail, type, payload);
        notification.registerEvent(new CustomerNotificationCreated(
                notification.id, notification.recipientId, notification.type, notification.payload));
        return notification;
    }

    /** Mark it read. Idempotent: re-reading keeps the first read time. */
    public void markRead() {
        if (readAt == null) {
            this.readAt = Instant.now();
        }
    }

    public boolean isRead() {
        return readAt != null;
    }

    public UUID id() {
        return id;
    }

    public UUID recipientId() {
        return recipientId;
    }

    public String customerEmail() {
        return customerEmail;
    }

    public NotificationType type() {
        return type;
    }

    public Payload payload() {
        return payload;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant readAt() {
        return readAt;
    }
}
