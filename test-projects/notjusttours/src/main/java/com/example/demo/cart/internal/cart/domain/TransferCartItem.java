package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.TransferWay;
import com.example.demo.cart.BookingFields;
import com.example.demo.cart.Breakdown;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.Party;
import com.example.demo.cart.TransferBreakdown;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A cart item for a transfer booking — a concrete {@link CartItem} subtype sharing the {@code cart_items} table
 * (single-table inheritance), tagged with the {@code TRANSFER} discriminator. Freezes the journey's direction, one
 * {@link TransferWay} snapshot per leg (1 = one-way, 2 = round trip) and the per-way priced {@link TransferBreakdown}.
 */
@Entity
@DiscriminatorValue("TRANSFER")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferCartItem extends CartItem {

    /** One-way or round trip — derived from the number of ways. */
    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_direction")
    private TransferBreakdown.Direction direction;

    /** The frozen per-leg snapshots (outbound, optional return), stored as JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "transfer_ways")
    private List<TransferWay> ways;

    /** This item's per-way priced breakdown, stored as JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "transfer_breakdown")
    private TransferBreakdown breakdown;

    /**
     * The transfer's booking fields — the global admin-managed general set plus the built-in per-leg airport/hotel
     * logistics fields, all main-traveller (PER_BOOKING). Frozen and fillable by the customer, stored as JSON; may be
     * empty when no general fields are configured and no leg touches an airport/hotel.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "transfer_fields")
    private BookingFields transferFields;

    /**
     * Whether every required transfer field is filled with valid data AND the contextual time answers sit in their
     * windows ({@link TransferContextualTimeRules}) — derived from {@link #transferFields} + {@link #ways}.
     */
    @Column(name = "transfer_fields_complete")
    private Boolean transferFieldsComplete;

    private TransferCartItem(UUID id, UUID ownerId, OwnerType ownerType, UUID markup, Party party, State state,
            TransferBreakdown.Direction direction, List<TransferWay> ways, TransferBreakdown breakdown,
            BookingFields transferFields) {
        super(id, ownerId, ownerType, markup, party, state);
        this.direction = direction;
        this.ways = ways;
        this.breakdown = breakdown;
        this.transferFields = transferFields;
        this.transferFieldsComplete = computeFieldsComplete();
    }

    /** Null when there are no fields; else per-field validity AND the contextual time windows. */
    private Boolean computeFieldsComplete() {
        return transferFields == null ? null
                : transferFields.complete() && TransferContextualTimeRules.satisfied(ways, transferFields);
    }

    /**
     * Create a new transfer cart item for an owner, held for {@code holdMinutes}, with a fresh id. {@code ways} are
     * the frozen per-leg snapshots and {@code wayNets} the parallel per-leg NET prices (marked up here); the
     * direction is inferred from the leg count. {@code transferFields} are the frozen booking fields (empty answers),
     * or {@code null}/empty when there are none to collect.
     */
    public static TransferCartItem create(UUID ownerId, OwnerType ownerType, UUID markup, Party party,
            long holdMinutes, List<TransferWay> ways, List<TransferBreakdown.WayNet> wayNets,
            BookingFields transferFields, java.time.Instant now) {
        TransferBreakdown.Direction direction = ways.size() >= 2
                ? TransferBreakdown.Direction.ROUND_TRIP
                : TransferBreakdown.Direction.ONE_WAY;
        State state = State.active(holdMinutes, now);
        TransferBreakdown breakdown = TransferBreakdown.priced(direction, wayNets);
        return new TransferCartItem(Ids.newId(), ownerId, ownerType, markup, party, state, direction,
                List.copyOf(ways), breakdown, transferFields);
    }

    @Override
    public Breakdown getBreakdown() {
        return breakdown;
    }

    /** The transfer's booking fields (frozen definitions + the customer's answers); may be empty. */
    public BookingFields getTransferFields() {
        return transferFields;
    }

    /** Whether every required transfer field is filled with valid data, or {@code null} when there are no fields. */
    public Boolean getTransferFieldsComplete() {
        return transferFieldsComplete;
    }

    /**
     * Complete when the transfer has no fields ({@code null}) or every required field is valid and the contextual
     * time answers sit in their windows. Derived live (not the stored column) so items persisted before a rule
     * change are re-judged at the pay gate.
     */
    @Override
    public boolean bookingComplete() {
        Boolean complete = computeFieldsComplete();
        return complete == null || complete;
    }

    /** Apply the customer's {@code answers} to the transfer fields and recompute the completeness flag. */
    @Override
    public void fillBookingFields(List<BookingFields.AnswerInput> answers) {
        if (transferFields == null) {
            return;
        }
        this.transferFields = transferFields.withAnswers(answers);
        this.transferFieldsComplete = computeFieldsComplete();
    }

    /** One-way or round trip. */
    public TransferBreakdown.Direction getDirection() {
        return direction;
    }

    /** The frozen per-leg snapshots (outbound, optional return). */
    public List<TransferWay> getWays() {
        return ways == null ? List.of() : List.copyOf(ways);
    }

    /**
     * Two transfer items are equal when they book the same selection: both are transfer items (the type) with the
     * same {@link Party} and the same ordered ways by {@code (tripId, date, time)}. Owner, id, markup and the priced
     * snapshots are intentionally ignored — this detects duplicate selections, not identity.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TransferCartItem other)) {
            return false;
        }
        return Objects.equals(party(), other.party()) && Objects.equals(selection(), other.selection());
    }

    @Override
    public int hashCode() {
        return Objects.hash(party(), selection());
    }

    /** The booking selection: each way's trip + pickup date/time, in order. */
    private List<String> selection() {
        return getWays().stream()
                .map(way -> way.tripId() + "|" + way.date() + "|" + way.time())
                .toList();
    }
}
