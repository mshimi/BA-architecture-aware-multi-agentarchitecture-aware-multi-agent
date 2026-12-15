package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.BookingFields;
import com.example.demo.cart.Breakdown;
import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.Party;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A cart item for an excursion booking — a concrete {@link CartItem} subtype sharing the {@code cart_items} table
 * (single-table inheritance), tagged with the {@code EXCURSION} discriminator. Its excursion-specific booking data
 * (excursion, departure date, time slot, optional pickup place) is added as the cart is reshaped.
 */
@Entity
@DiscriminatorValue("EXCURSION")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExcursionCartItem extends CartItem {

    /** Which excursion this item books: catalog id, live-listing id and slug — one column each. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "excursionId", column = @Column(name = "excursion_id")),
        @AttributeOverride(name = "slug", column = @Column(name = "slug"))
    })
    private ExcursionRef excursion;

    /** When the excursion departs: the service date and chosen time slot — one column each. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "date", column = @Column(name = "departure_date")),
        @AttributeOverride(name = "timeSlot", column = @Column(name = "time_slot"))
    })
    private Departure departure;

    /** The commercial references resolved for this item — one column each (schedule/price/cancellation required). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "scheduleId", column = @Column(name = "schedule_id")),
        @AttributeOverride(name = "priceRuleId", column = @Column(name = "price_rule_id")),
        @AttributeOverride(name = "offerId", column = @Column(name = "offer_id")),
        @AttributeOverride(name = "areaTransferId", column = @Column(name = "area_transfer_id")),
        @AttributeOverride(name = "areaTransferSnapshot", column = @Column(name = "area_transfer_snapshot")),
        @AttributeOverride(name = "cancellationId", column = @Column(name = "cancellation_id")),
        @AttributeOverride(name = "cancellationSnapshot", column = @Column(name = "cancellation_snapshot")),
        @AttributeOverride(name = "childrenPolicyId", column = @Column(name = "children_policy_id"))
    })
    private CommercialsRefs commercials;

    /** The chosen pickup place (hotel) id — derived from {@link #pickupSnapshot}, {@code null} when no pickup. */
    @Column(name = "pickup_place_id")
    private UUID pickupPlaceId;

    /** A frozen snapshot of the chosen pickup place, stored as JSON; {@code null} when no pickup was chosen. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "pickup_snapshot")
    private PickupSnapshot pickupSnapshot;

    /** This item's per-pax priced breakdown, stored as JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "excursion_breakdown")
    private ExcursionBreakdown breakdown;

    /** The excursion's custom booking fields, frozen and fillable by the customer, stored as JSON; may be empty. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "booking_fields")
    private BookingFields bookingFields;

    /** Whether every required booking field is filled with valid data — derived from {@link #bookingFields}. */
    @Column(name = "booking_fields_complete")
    private Boolean bookingFieldsComplete;

    /**
     * ON-REQUEST, <strong>frozen at add-to-cart</strong>: whether the supplier must confirm this booking before
     * the customer may pay. Copied from the quote when the item is built — the customer buys what they saw,
     * whatever the excursion's mode says later (see docs/features/on-request-booking.md). The column carries a
     * DB default so rows written before it existed load as {@code false} (instant — exactly what they were).
     */
    @Column(name = "on_request", nullable = false, columnDefinition = "boolean default false")
    private boolean onRequest;

    private ExcursionCartItem(UUID id, UUID ownerId, OwnerType ownerType, UUID markup, Party party,
            ExcursionRef excursion, Departure departure, PickupSnapshot pickupSnapshot, CommercialsRefs commercials,
            State state, ExcursionBreakdown breakdown, BookingFields bookingFields, boolean onRequest) {
        super(id, ownerId, ownerType, markup, party, state);
        this.excursion = excursion;
        this.departure = departure;
        this.pickupSnapshot = pickupSnapshot;
        this.pickupPlaceId = pickupSnapshot == null ? null : pickupSnapshot.id();
        this.commercials = commercials;
        this.breakdown = breakdown;
        this.bookingFields = bookingFields;
        this.bookingFieldsComplete = bookingFields == null ? null : bookingFields.complete();
        this.onRequest = onRequest;
    }

    /** Start building a new excursion cart item. */
    public static Builder builder() {
        return new Builder();
    }

    @Override
    public Breakdown getBreakdown() {
        return breakdown;
    }

    /** The commercial references (schedule/price/offer ids + the frozen transfer and cancellation snapshots). */
    public CommercialsRefs getCommercials() {
        return commercials;
    }

    /** Which excursion this item books (catalog id + slug). */
    public ExcursionRef getExcursion() {
        return excursion;
    }

    /** When this item departs — the service date and chosen time slot. */
    public Departure getDeparture() {
        return departure;
    }

    /** The chosen pickup place (hotel) id, or {@code null} when no pickup was chosen. */
    public UUID getPickupPlaceId() {
        return pickupPlaceId;
    }

    /** The frozen snapshot of the chosen pickup place, or {@code null} when no pickup was chosen. */
    public PickupSnapshot getPickupSnapshot() {
        return pickupSnapshot;
    }

    /** The excursion's booking fields (frozen definition + assignment + the customer's answers); may be empty. */
    public BookingFields getBookingFields() {
        return bookingFields;
    }

    /** Whether every required booking field is filled with valid data, or {@code null} when there are no fields. */
    public Boolean getBookingFieldsComplete() {
        return bookingFieldsComplete;
    }

    /** Complete when the excursion has no fields ({@code null}) or every required field is valid. */
    @Override
    public boolean bookingComplete() {
        return bookingFieldsComplete == null || bookingFieldsComplete;
    }

    /** Whether the supplier must confirm before payment — the flag frozen from the quote at add time. */
    @Override
    public boolean onRequest() {
        return onRequest;
    }

    /** Apply the customer's {@code answers} to the booking fields and recompute the completeness flag. */
    public void fillBookingFields(List<BookingFields.AnswerInput> answers) {
        if (bookingFields == null) {
            return;
        }
        this.bookingFields = bookingFields.withAnswers(answers);
        this.bookingFieldsComplete = bookingFields.complete();
    }

    /**
     * Two excursion items are equal when they book the same selection: both are excursion items (the type) with the
     * same {@link Party}, the same {@link Departure} and the same excursion ({@code excursionId}). Owner, id, markup
     * and the priced snapshots are intentionally ignored — this detects duplicate selections, not identity.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ExcursionCartItem other)) {
            return false;
        }
        return Objects.equals(party(), other.party())
            && Objects.equals(departure, other.departure)
            && Objects.equals(excursionId(), other.excursionId());
    }

    @Override
    public int hashCode() {
        return Objects.hash(party(), departure, excursionId());
    }

    private UUID excursionId() {
        return excursion == null ? null : excursion.excursionId();
    }

    /**
     * Fluent builder for an {@link ExcursionCartItem} — replaces the wide {@code create(...)} factory. On
     * {@link #build()} it assigns a fresh id, opens an active {@link State} held for {@code holdMinutes} and
     * computes the priced {@link ExcursionBreakdown} from the per-pax prices; {@code departure} and
     * {@code commercials} are required.
     */
    public static final class Builder {

        private UUID ownerId;
        private OwnerType ownerType;
        private UUID markup;
        private ExcursionRef excursion;
        private Departure departure;
        private PickupSnapshot pickupSnapshot;
        private CommercialsRefs commercials;
        private Party party;
        private long holdMinutes;
        private List<ExcursionBreakdown.PaxNet> pax;
        private Money offerSaving;
        private Money transferTotal;
        private BigDecimal markupPercentage;
        private BookingFields bookingFields;
        private boolean onRequest;

        private Builder() {
        }

        public Builder ownerId(UUID ownerId) {
            this.ownerId = ownerId;
            return this;
        }

        public Builder ownerType(OwnerType ownerType) {
            this.ownerType = ownerType;
            return this;
        }

        public Builder markup(UUID markup) {
            this.markup = markup;
            return this;
        }

        public Builder excursion(ExcursionRef excursion) {
            this.excursion = excursion;
            return this;
        }

        public Builder departure(Departure departure) {
            this.departure = departure;
            return this;
        }

        /** The frozen snapshot of the chosen pickup place, or {@code null} when no pickup was chosen. */
        public Builder pickup(PickupSnapshot pickupSnapshot) {
            this.pickupSnapshot = pickupSnapshot;
            return this;
        }

        public Builder commercials(CommercialsRefs commercials) {
            this.commercials = commercials;
            return this;
        }

        public Builder party(Party party) {
            this.party = party;
            return this;
        }

        public Builder holdMinutes(long holdMinutes) {
            this.holdMinutes = holdMinutes;
            return this;
        }

        /** The supplier NET price of each pax line (marked up on {@link #build()}). */
        public Builder pax(List<ExcursionBreakdown.PaxNet> pax) {
            this.pax = pax;
            return this;
        }

        /** The excursion's best offer as a supplier NET saving, or {@code null} when there is no offer. */
        public Builder offerSaving(Money offerSaving) {
            this.offerSaving = offerSaving;
            return this;
        }

        /** The whole-party transfer surcharge as a supplier NET total, or {@code null} when no transfer applies. */
        public Builder transferTotal(Money transferTotal) {
            this.transferTotal = transferTotal;
            return this;
        }

        /** The platform markup percentage applied to every NET line when the breakdown is priced. */
        public Builder markupPercentage(BigDecimal markupPercentage) {
            this.markupPercentage = markupPercentage;
            return this;
        }

        /** The excursion's frozen booking fields (empty answers), or {@code null}/empty when there are none. */
        public Builder bookingFields(BookingFields bookingFields) {
            this.bookingFields = bookingFields;
            return this;
        }

        /** Whether the supplier must confirm before payment — frozen from the quote (default: instant). */
        public Builder onRequest(boolean onRequest) {
            this.onRequest = onRequest;
            return this;
        }

        public ExcursionCartItem build(java.time.Instant now) {
            Objects.requireNonNull(departure, "an excursion cart item must have a departure");
            Objects.requireNonNull(commercials, "an excursion cart item must have commercial references");
            State state = State.active(holdMinutes, now);
            ExcursionBreakdown breakdown = ExcursionBreakdown.priced(pax, offerSaving, transferTotal, markupPercentage);
            return new ExcursionCartItem(Ids.newId(), ownerId, ownerType, markup, party, excursion, departure,
                    pickupSnapshot, commercials, state, breakdown, bookingFields, onRequest);
        }
    }
}
