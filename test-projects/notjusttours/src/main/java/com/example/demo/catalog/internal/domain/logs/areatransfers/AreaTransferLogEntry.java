package com.example.demo.catalog.internal.domain.logs.areatransfers;

import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A persisted, historical reference copy of an {@link AreaTransfer} rule — the catalog's record of every
 * transfer rule that has ever existed on an excursion, whether still active or since removed.
 *
 * <p><strong>Event-driven, write-only via listeners.</strong> This aggregate never publishes events; it only
 * reacts to them. When a transfer rule is added to an {@link Excursion}, a listener calls {@link #activeFrom}
 * to create an {@link State#ACTIVE} record; when the rule is removed, the listener loads the record by id and
 * calls {@link #deactivate()} (it is never deleted). Because it mirrors {@code AreaTransfer} for history, it
 * snapshots that rule's data — {@code areaId}, {@code pickupWindow}, {@code cost} — plus the owning
 * {@code excursionId}, its lifecycle {@link State}, and the created / deactivated timestamps.
 *
 * <p>The primary key <em>is</em> the transfer rule's id (one record per rule), so the "removed" event can find
 * the exact record to deactivate.
 */
@Entity
@Table(name = "area_transfer_log_entries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AreaTransferLogEntry {

    /** Whether the underlying transfer rule is still in effect on its excursion. */
    public enum State {
        ACTIVE,
        INACTIVE
    }

    /** The transfer rule's id (same value as {@link AreaTransfer#id()}); one record per rule. */
    @Id
    @Column(name = "id")
    private UUID id;

    /** The excursion the rule belonged to. */
    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    /** The area the rule covered (→ geography Area). */
    @Column(name = "area_id", nullable = false)
    private UUID areaId;

    /** Snapshot of the rule's pickup window. */
    @Embedded
    private PickupTimeWindow pickupWindow;

    /** Snapshot of the rule's cost (this entity chooses how the storage-agnostic Money is persisted). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "cost_amount", precision = 19, scale = 4)),
        @AttributeOverride(name = "currency", column = @Column(name = "cost_currency", length = 3))
    })
    private Money cost;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private State state;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    /** Record a newly added transfer rule as an active history entry. */
    public static AreaTransferLogEntry activeFrom(UUID excursionId, AreaTransfer transfer) {
        Objects.requireNonNull(excursionId, "excursionId must not be null");
        Objects.requireNonNull(transfer, "transfer must not be null");
        AreaTransferLogEntry entry = new AreaTransferLogEntry();
        entry.id = transfer.id();
        entry.excursionId = excursionId;
        entry.areaId = transfer.areaId();
        entry.pickupWindow = transfer.pickupWindow();
        entry.cost = transfer.cost();
        entry.state = State.ACTIVE;
        entry.createdAt = Instant.now();
        return entry;
    }

    /** Mark the rule as removed; idempotent (a no-op if already inactive). */
    public void deactivate() {
        if (state == State.INACTIVE) {
            return;
        }
        this.state = State.INACTIVE;
        this.deactivatedAt = Instant.now();
    }
}