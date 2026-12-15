package com.example.demo.catalog.internal.domain.logs.cancellations;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A persisted, historical reference copy of a {@link CancellationPolicy} — the catalog's record of every
 * cancellation (refund) policy that has ever existed on an excursion, whether still active or since
 * removed/replaced.
 *
 * <p><strong>Event-driven, write-only via listeners.</strong> This aggregate never publishes events; it only
 * reacts to them. When a cancellation policy is set on an {@link Excursion}, a listener calls {@link #activeFrom}
 * to create an {@link State#ACTIVE} record; when the policy is removed (or replaced), the listener loads the
 * record by id and calls {@link #deactivate()} (it is never deleted). Because it mirrors {@code CancellationPolicy}
 * for history it snapshots that policy's data — {@code name}, {@code notes} and the {@code tiers} (as JSON, the
 * same way the excursion stores its policy) — plus the owning {@code excursionId}, its lifecycle {@link State},
 * and the created / deactivated timestamps.
 *
 * <p>The primary key <em>is</em> the policy's id (one record per policy), so the "removed" event can find the
 * exact record to deactivate. An immutable {@code CancellationPolicy} that "changes" surfaces as remove-old +
 * add-new, so the history keeps the old (now inactive) row and a fresh active row for the new version.
 */
@Entity
@Table(name = "cancellation_policy_log_entries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CancellationPolicyLogEntry {

    /** Whether the underlying cancellation policy is still assigned to its excursion. */
    public enum State {
        ACTIVE,
        INACTIVE
    }

    /** The policy's id (same value as {@link CancellationPolicy#id()}); one record per policy. */
    @Id
    @Column(name = "id")
    private UUID id;

    /** The excursion the policy belonged to. */
    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    /** Snapshot of the policy's name. */
    @Column(name = "policy_name", nullable = false)
    private String name;

    /** Snapshot of the policy's notes (free text; may be empty). */
    @Column(name = "notes", length = 2000)
    private String notes;

    /** Snapshot of the policy's refund tiers, persisted as a single JSON(B) document (as on the excursion). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tiers")
    private List<CancellationTier> tiers;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false)
    private State state;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    /** Record a newly set cancellation policy as an active history entry. */
    public static CancellationPolicyLogEntry activeFrom(UUID excursionId, CancellationPolicy policy) {
        Objects.requireNonNull(excursionId, "excursionId must not be null");
        Objects.requireNonNull(policy, "policy must not be null");
        CancellationPolicyLogEntry entry = new CancellationPolicyLogEntry();
        entry.id = policy.id();
        entry.excursionId = excursionId;
        entry.name = policy.name();
        entry.notes = policy.notes();
        entry.tiers = List.copyOf(policy.tiers());
        entry.state = State.ACTIVE;
        entry.createdAt = Instant.now();
        return entry;
    }

    /** Mark the policy as removed; idempotent (a no-op if already inactive). */
    public void deactivate() {
        if (state == State.INACTIVE) {
            return;
        }
        this.state = State.INACTIVE;
        this.deactivatedAt = Instant.now();
    }

    // ── Read accessors (for tests / any future read model) ────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public String name() {
        return name;
    }

    public String notes() {
        return notes;
    }

    public List<CancellationTier> tiers() {
        return tiers;
    }

    public State state() {
        return state;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant deactivatedAt() {
        return deactivatedAt;
    }
}
