package com.example.demo.catalog.internal.domain.logs.childrenpolicies;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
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
 * A persisted, historical reference copy of a {@link ChildrenPolicy} — the catalog's record of every children
 * (pricing) policy that has ever existed on an excursion, whether still active or since removed/replaced.
 *
 * <p><strong>Event-driven, write-only via listeners.</strong> This aggregate never publishes events; it only
 * reacts to them. When a children policy is added to an {@link Excursion}, a listener calls {@link #activeFrom}
 * to create an {@link State#ACTIVE} record; when the policy is removed (or replaced), the listener loads the
 * record by id and calls {@link #deactivate()} (it is never deleted). Because it mirrors {@code ChildrenPolicy}
 * for history it snapshots that policy's data — {@code name}, {@code usage} and the {@code bands} (as JSON, the
 * same way the excursion stores its policies) — plus the owning {@code excursionId}, its lifecycle {@link State},
 * and the created / deactivated timestamps.
 *
 * <p>The primary key <em>is</em> the policy's id (one record per policy), so the "removed" event can find the
 * exact record to deactivate. An immutable {@code ChildrenPolicy} that "changes" surfaces as remove-old +
 * add-new, so the history keeps the old (now inactive) row and a fresh active row for the new version.
 */
@Entity
@Table(name = "children_policy_log_entries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChildrenPolicyLogEntry {

    /** Whether the underlying children policy is still assigned to its excursion. */
    public enum State {
        ACTIVE,
        INACTIVE
    }

    /** The policy's id (same value as {@link ChildrenPolicy#id()}); one record per policy. */
    @Id
    @Column(name = "id")
    private UUID id;

    /** The excursion the policy belonged to. */
    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    /** Snapshot of the policy's name. */
    @Column(name = "policy_name", nullable = false)
    private String name;

    /** Snapshot of the policy's usage (which price it applies to). */
    @Enumerated(EnumType.STRING)
    @Column(name = "policy_usage", nullable = false)
    private ChildrenPolicyUsage usage;

    /** Snapshot of the policy's age bands, persisted as a single JSON(B) document (as on the excursion). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "bands")
    private List<ChildAgeBand> bands;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false)
    private State state;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    /** Record a newly added children policy as an active history entry. */
    public static ChildrenPolicyLogEntry activeFrom(UUID excursionId, ChildrenPolicy policy) {
        Objects.requireNonNull(excursionId, "excursionId must not be null");
        Objects.requireNonNull(policy, "policy must not be null");
        ChildrenPolicyLogEntry entry = new ChildrenPolicyLogEntry();
        entry.id = policy.id();
        entry.excursionId = excursionId;
        entry.name = policy.name();
        entry.usage = policy.usage();
        entry.bands = List.copyOf(policy.bands());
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

    public ChildrenPolicyUsage usage() {
        return usage;
    }

    public List<ChildAgeBand> bands() {
        return bands;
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
