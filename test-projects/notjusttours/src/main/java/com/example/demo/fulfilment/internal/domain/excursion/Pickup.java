package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.money.Settlement;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.TransferBreakdown;
import com.example.demo.shared.domain.Ids;
import com.example.demo.fulfilment.internal.domain.service.PickupTime;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The pickup that brings the customer to their trip — frozen place, priced on its own, with the real collection
 * time arriving later (usually the day before). Its money is its own, never mixed with the excursion's; the
 * trip's totals roll both up.
 *
 * <p><strong>Called {@code Pickup}, not {@code Transfer}.</strong> It was the latter, sitting inside
 * {@code excursion} while {@code transfer} is a whole other kind of booking — two unrelated things one word
 * apart, in a module where the difference between them decides how the money settles. What it shares with a
 * {@code Ride} is value objects ({@code PickupTime}, {@code Sales}, {@code Cost}, {@code TransferBreakdown}),
 * not a name and not a supertype.
 *
 * <p>Its own table ({@code fulfilment_trip_transfers}, referenced from the trip row) so the trip stays readable
 * and the transfer's money can never be mistaken for the trip's own.
 */
@Entity(name = "FulfilmentTripTransfer")
@Table(name = "fulfilment_trip_transfers")
public class Pickup {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** Where they are collected — frozen as it read when sold. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "location")
    private Place location;

    /** The real collection time, set close to departure. */
    @Column(name = "pickup_time")
    private LocalTime pickupTime;

    /** Where that time stands. */
    @Embedded
    private PickupTime pickupTimeState;

    /** What the customer pays for the transfer. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "net_sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "net_sales_eur", precision = 19, scale = 4))
    private Sales sales;

    /** What the transfer supplier is owed. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "cost_amount", precision = 19, scale = 4))
    private Cost cost;

    /** How the transfer's price was arrived at — the transfer only. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "breakdown")
    private TransferBreakdown breakdown;

    /** How it was cancelled — {@code null} while it is not; the trip it belonged to stands either way. */
    @Embedded
    private Cancellation cancellation;



    public Boolean isCancelled (){
        return cancellation != null;
    }

    /**
     * Mark the pickup cancelled because the whole trip was, carrying no figures of its own.
     *
     * <p>The trip's {@code totalSales} and {@code totalCost} already include this pickup, so the trip's own
     * {@link Cancellation} settles both together. Writing a second money record here would count the same
     * refund twice. What must still happen is the state: without it {@link #isCancelled()} answers
     * {@code false} on a dead trip, and every voucher, manifest and screen that asks the pickup directly is
     * told it is still running.
     */
    void cancelWithTrip(CancellationRequest request) {
        if (isCancelled()) {
            return;
        }
        this.cancellation = Cancellation.of(request.at(), request.by(), request.byRole(), request.reason(),
                request.note(), request.supplierNote(), null, false, null, null, null, null);
    }

    /**
     * Call the pickup off on its own — the trip it belongs to stands, and the customer makes their own way
     * there.
     *
     * <p>Takes {@code refundPercent} already worked out rather than a policy and a clock, because a transfer
     * has neither: the terms frozen onto the TRIP are the terms this pickup is cancelled under, and the trip
     * is the only thing that holds them. Passing the answer keeps the policy in one place instead of teaching
     * a second class how to read tiers.
     *
     * <p>Package-private: only {@code Trip} may call it, and only from its own {@code cancelPickup} — a
     * pickup is never cancelled behind the back of the trip whose totals have to shed its figures.
     */
    /**
     * Record the collection time the supplier organised — the trip routes {@code SetPickupTime} here. Takes
     * the TIME as well as the stamp: the previous signature moved only the state machine and silently
     * dropped the hour being set, so {@link #pickupTime()} stayed whatever it was minted with.
     */
    void setPickupTime(LocalTime time, java.time.Instant at, String note, java.util.UUID by) {
        this.pickupTime = time;
        this.pickupTimeState = pickupTimeState == null
                ? PickupTime.pending(at).set(at, note, by)
                : pickupTimeState.set(at, note, by);
    }

    /** The moved time has been seen — {@code ADJUSTED} reads {@code SET} again. Whether anything moved. */
    boolean acknowledgePickupChange(java.time.Instant at, String note, java.util.UUID by) {
        if (pickupTimeState == null) {
            return false;
        }
        java.util.Optional<PickupTime> seen = pickupTimeState.acknowledged(at, note, by);
        seen.ifPresent(state -> this.pickupTimeState = state);
        return seen.isPresent();
    }

    Settlement cancel(int refundPercent, CancellationRequest request) {
        // Decided terms settle exactly as stated; without them the tier the trip read decides.
        Settlement settled = request.terms() != null
                ? Settlement.decided(sales, cost,
                        request.terms().refundFor(sales), request.terms().owedFor(cost))
                : Settlement.byPolicy(sales, cost, refundPercent);
        this.cancellation = Cancellation.of(request.at(), request.by(), request.byRole(), request.reason(),
                request.note(), request.supplierNote(), null, request.refundBorneBySupplier(),
                settled.kept(), settled.owed(), settled.refunded(), settled.released());
        return settled;
    }

    /** This pickup's own price — what the trip's totals shed when it is cancelled on its own. */
    public Sales sales() {
        return sales;
    }

    /** This pickup's own cost — the other half of what the trip's totals shed. */
    public Cost cost() {
        return cost;
    }

    /** Where the collection time stands — {@code null} where none was ever organised. */
    public PickupTime pickupTimeState() {
        return pickupTimeState;
    }

    /** How the transfer's price was arrived at — the transfer only. */
    public TransferBreakdown breakdown() {
        return breakdown;
    }

    /** Its identity, so a settlement can name what was cancelled — and the read side address it. */
    public UUID id() {
        return id;
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    /** Where they are collected — frozen as it read when sold. */
    public Place location() {
        return location;
    }

    /** The real collection time — {@code null} until the supplier organises the run. */
    public LocalTime pickupTime() {
        return pickupTime;
    }

    /** Whether a collection time has been settled at all — what "we'll tell you the evening before" keys on. */
    public boolean timeAnnounced() {
        return pickupTimeState != null && pickupTimeState.isSet();
    }

    /** How it was cancelled — {@code null} while it stands. */
    public Cancellation cancellation() {
        return cancellation;
    }

    /**
     * Nothing owed to the transfer supplier — the zero this pickup's cost becomes when it is called off,
     * in its own currency so the figure stays comparable with the one it replaces.
     *
     * <p>The counterpart, what is released, is simply the cost as it stands: charged plus released always
     * equals the whole, which is what keeps a cancellation from losing money between its two halves.
     */
    private Cost voidCost() {
        return cost.zeroed();
    }



    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {

        private final Pickup transfer = new Pickup();

        private Builder() {
            transfer.id = Ids.newId();
        }

        public Builder location(Place location) {
            transfer.location = location;
            return this;
        }

        public Builder pickupTime(LocalTime pickupTime) {
            transfer.pickupTime = pickupTime;
            return this;
        }

        public Builder pickupTimeState(PickupTime pickupTimeState) {
            transfer.pickupTimeState = pickupTimeState;
            return this;
        }

        public Builder sales(Sales sales) {
            transfer.sales = sales;
            return this;
        }

        public Builder cost(Cost cost) {
            transfer.cost = cost;
            return this;
        }

        public Builder breakdown(TransferBreakdown breakdown) {
            transfer.breakdown = breakdown;
            return this;
        }

        public Pickup build() {
            return transfer;
        }
    }
}
