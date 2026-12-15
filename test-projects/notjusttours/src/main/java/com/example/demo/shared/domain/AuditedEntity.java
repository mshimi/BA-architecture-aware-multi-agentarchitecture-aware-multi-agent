package com.example.demo.shared.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Base class for entities whose rows must record <em>who wrote them and when</em> — populated by Spring Data's
 * auditing listener at persist time, never by hand and never updated afterwards ({@code updatable = false}).
 * {@link #createdAt()} is <strong>record time</strong>, deliberately distinct from any business timestamp the
 * entity carries (a ledger entry's {@code occurredAt}, say): the two differ whenever an event is recorded
 * after the fact (webhook redelivery, a backfilled settlement).
 *
 * <p>{@link #createdBy()} is the authenticated user's id (the JWT subject) and is {@code null} when no user
 * was on the thread — async event listeners, scheduled jobs, webhook deliveries. Null therefore reads as
 * "the system", not as missing data. The auditor lookup lives in
 * {@code com.example.demo.shared.infrastructure.JpaAuditingConfig}.
 *
 * <p>Subclassing is opt-in per aggregate and each subclass's table needs the {@code created_at} /
 * {@code created_by} columns added by migration first ({@code ddl-auto=validate} — Hibernate will refuse to
 * boot otherwise, which is the point). Spring auditing records who/when but not <em>what</em> changed, and the
 * trail dies with the row; where history must survive deletes, that's Envers territory, not this class.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class AuditedEntity {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    /** When this row was written (record time, not business time). */
    public Instant createdAt() {
        return createdAt;
    }

    /** The authenticated user who wrote this row, or {@code null} for system-originated rows. */
    public UUID createdBy() {
        return createdBy;
    }
}
