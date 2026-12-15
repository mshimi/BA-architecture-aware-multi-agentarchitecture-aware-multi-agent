package com.example.demo.support.internal.domain;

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

/**
 * One entry in a ticket's audit log — recorded for admin metadata mutations and close. Distinct from the published
 * {@link com.example.demo.support.SupportEvent}s: this is a persisted before/after record for the admin timeline.
 * Customer messages, admin replies and waiting-state changes are <strong>not</strong> audited.
 */
@Entity
@Table(name = "support_ticket_audit_entries", indexes = {
        @Index(name = "idx_support_audit_ticket", columnList = "ticket_id, created_at")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketAuditEntry {

    @Id
    private UUID id;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private TicketAuditType type;

    @Column(name = "actor_admin_id", nullable = false)
    private UUID actorAdminId;

    @Column(name = "from_value")
    private String fromValue;

    @Column(name = "to_value")
    private String toValue;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    private TicketAuditEntry(UUID ticketId, TicketAuditType type, UUID actorAdminId, String fromValue,
            String toValue) {
        this.id = UUID.randomUUID();
        this.ticketId = ticketId;
        this.type = type;
        this.actorAdminId = actorAdminId;
        this.fromValue = fromValue;
        this.toValue = toValue;
        this.createdAt = Instant.now();
    }

    /** Record a metadata change (from/to are both null for a close). */
    public static TicketAuditEntry record(UUID ticketId, TicketAuditType type, UUID actorAdminId, String fromValue,
            String toValue) {
        return new TicketAuditEntry(ticketId, type, actorAdminId, fromValue, toValue);
    }

    public UUID id() {
        return id;
    }

    public UUID ticketId() {
        return ticketId;
    }

    public TicketAuditType type() {
        return type;
    }

    public UUID actorAdminId() {
        return actorAdminId;
    }

    public String fromValue() {
        return fromValue;
    }

    public String toValue() {
        return toValue;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
