package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.money.MoneyAdjustment;
import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureRequirement;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureReadiness;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureChecker;
import com.example.demo.fulfilment.TripException;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.money.Settlement;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRules;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.operations.NoShowRecord;
import com.example.demo.fulfilment.internal.domain.service.Origin;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationSettlement;

/**
 * The one excursion a booking is for — one trip, one date, one operator, one price; one Trip is one Booking.
 * Changes edit this trip in place, and every change bumps its {@code @Version}: the counter says how many
 * times the trip has moved since it was sold, and a concurrent edit loses instead of silently overwriting.
 *
 * <p>Columns for what ops filters on (states, schedule, money, origin); JSONB for what was frozen at sale and
 * is only rendered (policy, breakdown, fields, snapshot).
 */
@org.hibernate.envers.Audited
@Entity(name = "FulfilmentTrip")
@Table(name = "fulfilment_trips", indexes = {
        @Index(name = "idx_fulf_trips_departure", columnList = "departure_date"),
        @Index(name = "idx_fulf_trips_supplier", columnList = "supplier_id"),
        @Index(name = "idx_fulf_trips_excursion", columnList = "excursion_id"),
        @Index(name = "idx_fulf_trips_customer_status", columnList = "customer_status"),
        @Index(name = "idx_fulf_trips_supplier_status", columnList = "supplier_status")})
public class Trip implements ClosureReadiness {

    /** The trip's own identity — stable for its whole life; finance and events key off it. */
    @Id
    @Column(name = "id", nullable = false)
    UUID id;

    /**
     * Climbs by one on every change to this row and rejects concurrent edits. Not {@code nullable = false}
     * here: ddl-auto would emit {@code ADD COLUMN ... NOT NULL} without a default, which Postgres rejects on
     * a populated table — data.sql backfills and tightens the column instead.
     */
    @Version
    @Column(name = "version")
    private long version;

    /** What this trip is and who runs it. */
    @Embedded
    ExcursionRef excursionRef;

    /**
     * How the excursion is run — {@code SHARED} / {@code PRIVATE}. The frozen snapshot carries this too, but
     * ops filters whole lists by it ("every private trip this week"), and the module's rule is columns for
     * what is asked, JSON for what is shown. Null on a trip minted while the excursion was not live, where
     * there was no snapshot to copy it from.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "excursion_kind", length = 16)
    ExcursionSnapshot.Kind excursionKind;

    /** How this trip came to be — first purchase or a change of another — who made it, and why. */
    @Embedded
    Origin origin;

    /** Where the trip stands with the customer. */
    @Embedded
    CustomerState customerState;

    /** Where the conversation with the supplier stands. Not a gate. */
    @Embedded
    SupplierState supplierState;

    /** The order this trip was bought under. */
    @Column(name = "order_id")
    UUID orderId;

    /** The order line it came from. */
    @Column(name = "order_item_id")
    UUID orderItemId;

    /** When it departs. */
    @Embedded
    Schedule schedule;

    /** Who is travelling. */
    @Embedded
    Party party;

    /** The terms it can be cancelled under, frozen when it was sold. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cancellation_policy")
    CancellationPolicy cancellationPolicy;

    /**
     * What the customer paid when the trip was sold — the excursion plus its transfer, as first agreed.
     *
     * <p><strong>Written once and never again.</strong> Every column carries {@code updatable = false}, so
     * Hibernate leaves them out of every {@code UPDATE} it generates: an assignment after the insert is not
     * rejected, it simply never reaches the database. The builder is the only thing that sets them, and only
     * the minting factory runs the builder.
     *
     * <p>Its whole purpose is to be the fixed point {@link #totalSales} is measured against. That figure
     * moves — cancelling the pickup sheds the pickup's share from it — and once it has moved there is
     * otherwise no record of what was originally charged, which is exactly what a refund has to be checked
     * against and what an invoice has to show.
     */
    @Embedded
    @AttributeOverride(name = "currency",
            column = @Column(name = "original_sales_currency", length = 3, updatable = false))
    @AttributeOverride(name = "sales",
            column = @Column(name = "original_sales_amount", precision = 19, scale = 4, updatable = false))
    @AttributeOverride(name = "netSales",
            column = @Column(name = "original_net_sales_amount", precision = 19, scale = 4, updatable = false))
    @AttributeOverride(name = "netSalesEur",
            column = @Column(name = "original_net_sales_eur", precision = 19, scale = 4, updatable = false))
    Sales originalSales;

    /**
     * What the suppliers were owed when the trip was sold — the excursion plus its transfer, as first agreed.
     * Written once, on the same terms as {@link #originalSales}, and for the same reason: {@link #totalCost}
     * moves, this does not.
     */
    @Embedded
    @AttributeOverride(name = "currency",
            column = @Column(name = "original_cost_currency", length = 3, updatable = false))
    @AttributeOverride(name = "cost",
            column = @Column(name = "original_cost_amount", precision = 19, scale = 4, updatable = false))
    Cost originalCost;

    /** What the customer pays for the whole trip — the excursion plus its transfer. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "total_sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "total_sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "total_net_sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "total_net_sales_eur", precision = 19, scale = 4))
    Sales totalSales;

    /** What the suppliers are owed for the whole trip — the excursion plus its transfer. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "total_cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "total_cost_amount", precision = 19, scale = 4))
    Cost totalCost;

    /** What the customer pays for the excursion itself. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "trip_sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "trip_sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "trip_net_sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "trip_net_sales_eur", precision = 19, scale = 4))
    Sales tripSales;

    /** What the excursion supplier is owed for it. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "trip_cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "trip_cost_amount", precision = 19, scale = 4))
    Cost tripCost;

    /** How the excursion's own price was built — the transfer is not in here. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "trip_breakdown")
    TripBreakdown tripBreakdown;

    /** The questions this trip asked, what was answered, and the rule for still changing the answers. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "booking_fields")
    BookingFields bookingFields;

    /** The excursion as the customer saw it when they booked — frozen. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "excursion_snapshot")
    ExcursionSnapshot excursionSnapshot;

    /**
     * Where the customer is told to be, as it stands now — {@code null} where they are being collected, or
     * where the trip was minted with no snapshot to copy one from.
     *
     * <p>Copied from {@link #excursionSnapshot} at mint and free to move afterwards. The snapshot's copy is
     * what they were shown and never changes; this is where to go. See {@link MeetingPoint}.
     */
    @Embedded
    MeetingPoint meetingPoint;

    /** How it was cancelled — {@code null} while it is not. */
    @Embedded
    Cancellation cancellation;

    /**
     * What was settled when the customer did not come — {@code null} while nobody has said they didn't.
     * Kept apart from {@link #cancellation} on purpose: a cancellation is a trip that never ran, a no-show is
     * one that did, and one set of columns for both would erase the difference that matters most.
     */
    @Embedded
    private NoShowRecord noShow;


    /**
     * The customer's overall rating once they reviewed this trip — {@code null} until then. Denormalised
     * from the review module at submit: the review row holds the full answer and stays the truth; this is
     * the operational stamp beside the other outcome facts.
     */
    @Column(name = "review_rating")
    private Integer reviewRating;

    /** When the review was submitted — {@code null} while {@link #reviewRating} is. */
    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    /**
     * The pickup that brings them to the trip — {@code null} when they make their own way.
     *
     * <p>{@code @NotAudited}: the version timeline audits the TRIP; the pickup is its own entity and would
     * need its own audit table to ride along. Its time moves are already stamped on {@code PickupTime}, so
     * the timeline loses only the raw history of a child the office reads live anyway.
     */
    @org.hibernate.envers.NotAudited
    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "transfer_id")
    Pickup pickup;






    // ── cancellation ─────────────────────────────────────────────────────────────────────────

    /**
     * Call the trip off — the excursion and its pickup together.
     *
     * <p>The trip's whole life is its booking's, so this is what {@code ExcursionBooking.cancel} comes down
     * to. Distinct from {@link #cancelPickup} because the two settle differently: this one ends the
     * agreement, that one leaves it standing and only drops how the customer gets there.
     *
     * <p>Takes {@code now} because the fee depends on it and nothing on this trip can supply it: the frozen
     * policy's tiers are deadlines, so which one is still open is a question about the moment of cancelling,
     * not about the trip. The {@code request} carries the rest of what the trip cannot know — when, who, in
     * what capacity, why — in one object instead of a parameter per circumstance.
     *
     * @return the {@link CancellationSettlement} the act came to; empty when the trip was already cancelled,
     *         in which case nothing moved and nothing was settled
     * @throws TripException.TripNotCancellable when the trip ran, or the customer failed to take it, or it was
     *         superseded — outcomes a cancellation cannot undo
     */
    public Optional<CancellationSettlement> cancelWholeTrip(LocalDateTime now, CancellationRequest request) {
        if (CancellationRules.alreadyCancelled(customerState)) {
            return Optional.empty();
        }
        if (!CancellationRules.stillHeld(customerState)) {
            throw new TripException.TripNotCancellable(id, customerState == null ? null : customerState.status());
        }
        if (CancellationRules.dayHasPassed(serviceDay(), now)) {
            throw new TripException.TripAlreadyDeparted(id, serviceDay());
        }

        // Decided terms settle exactly as stated; without them the frozen ladder answers, as it always has.
        // A decided settlement records no tier — a special condition follows none.
        Settlement settled = request.terms() != null
                ? Settlement.decided(totalSales, totalCost,
                        request.terms().refundFor(totalSales), request.terms().owedFor(totalCost))
                : Settlement.byPolicy(totalSales, totalCost,
                        CancellationRules.refundPercent(cancellationPolicy, now));
        UUID tierId = request.terms() != null || cancellationPolicy == null ? null
                : cancellationPolicy.tierFor(now).map(CancellationPolicy.Tier::id).orElse(null);

        this.cancellation = Cancellation.of(request.at(), request.by(), request.byRole(), request.reason(),
                request.note(), request.supplierNote(), tierId, request.refundBorneBySupplier(),
                settled.kept(), settled.owed(), settled.refunded(), settled.released());
        this.customerState = CustomerState.of(CustomerState.Status.CANCELLED, request.at(), request.note(),
                request.by());

        // Marked, but with no figures of its own: the trip's totals already roll the pickup up, so a second
        // money record would count the same refund twice — while leaving it unmarked would read as live.
        if (pickup != null) {
            pickup.cancelWithTrip(request);
        }

        // What still stands. originalSales/originalCost keep what was first agreed, so both survive.
        this.totalSales = settled.kept();
        this.totalCost = settled.owed();

        return Optional.of(new CancellationSettlement(id,
                excursionRef == null ? null : excursionRef.excursionId(),
                excursionRef == null ? null : excursionRef.supplierId(),
                settled.kept(), settled.refunded(), settled.owed(), settled.released(),
                supplierState != null && supplierState.needsCancellationNotice()));
    }

    /** The day the trip runs — what the cancellation window is judged against. */
    private java.time.LocalDate serviceDay() {
        return schedule == null ? null : schedule.departureDate();
    }


    /**
     * Call off only the pickup transfer — the customer keeps the excursion and makes their own way to the
     * meeting point.
     *
     * <p>The trip itself is untouched. What has to move is the trip's own totals, which include the
     * transfer's price and cost: they shed its figures, and the transfer records its own cancellation.
     */
    Optional<CancellationSettlement> cancelPickup(LocalDateTime now, CancellationRequest request) {
        if (pickup == null || pickup.isCancelled()) {
            return Optional.empty(); // nothing bought, or already called off
        }
        if (pickupIsRequired()) {
            throw new TripException.PickupNotCancellable(id);
        }
        if (!CancellationRules.stillHeld(customerState)) {
            throw new TripException.TripNotCancellable(id, customerState == null ? null : customerState.status());
        }
        if (CancellationRules.dayHasPassed(serviceDay(), now)) {
            throw new TripException.TripAlreadyDeparted(id, serviceDay());
        }

        // The trip owns the frozen terms; the pickup has none of its own, so the trip reads the tier and the
        // pickup settles against it. That is why the percent is passed rather than the policy.
        Settlement settled = pickup.cancel(CancellationRules.refundPercent(cancellationPolicy, now), request);

        // The trip stands, but its totals included the pickup — so they shed exactly what the pickup keeps.
        this.totalSales = totalSales.less(pickup.sales());
        this.totalCost = totalCost.less(pickup.cost());

        return Optional.of(new CancellationSettlement(pickup.id(),
                excursionRef == null ? null : excursionRef.excursionId(),
                null, // the pickup's supplier is not recorded separately from the excursion's
                settled.kept(), settled.refunded(), settled.owed(), settled.released(),
                supplierState != null && supplierState.needsCancellationNotice()));
    }


    // ── Builder ─────────────────────────────────────────────────────────────────────────


    // ── operations ───────────────────────────────────────────────────────────────────────────

    /**
     * Apply an operation.
     *
     * <p><strong>A routing table, not logic.</strong> Every case is one line: ask the value object that owns
     * the state, adopt what it hands back, or refuse. Nothing here decides whether a move is legal — that is
     * the value object's table, and the value object is embedded by a ride too, so the rule exists once.
     *
     * <p>The {@code switch} is exhaustive over a sealed type on purpose: an eighth operation will not compile
     * until this method has an answer for it.
     */
    public OperationOutcome apply(ServiceOperation op) {
        return switch (op) {
            case ServiceOperation.MoveSupplier o -> {
                if (supplierState != null && supplierState.status() == o.to()) {
                    yield OperationOutcome.unchanged(id, op);
                }
                this.supplierState = require(supplierState == null ? java.util.Optional.<SupplierState>empty()
                        : supplierState.moveTo(o.to(), o.at(), o.note(), o.by()), op, "no step leads there");
                yield OperationOutcome.changed(id, op);
            }
            case ServiceOperation.Complete o -> {
                requireMomentPassed(o.now(), op);
                this.customerState = require(customerState == null ? java.util.Optional.<CustomerState>empty()
                        : customerState.moveTo(CustomerState.Status.COMPLETED, o.at(), o.note(), o.by()),
                        op, "it is no longer held by the customer");
                yield OperationOutcome.changed(id, op);
            }
            case ServiceOperation.MarkNoShow o -> {
                requireMomentPassed(o.now(), op);
                this.customerState = require(customerState == null ? java.util.Optional.<CustomerState>empty()
                        : customerState.moveTo(CustomerState.Status.NO_SHOW, o.at(), o.note(), o.by()),
                        op, "it is no longer held by the customer");
                this.noShow = NoShowRecord.of(o.at(), o.by(), o.role(), o.note(), totalSales, totalCost,
                        o.refundToCustomer(), o.stillOwedToSupplier());
                yield OperationOutcome.changed(id, op);
            }
            case ServiceOperation.AnswerBookingField o -> {
                if (o.role() == ActorRole.CUSTOMER && (bookingFields == null
                        || bookingFields.rule() == null
                        || !bookingFields.rule().allowsChangeAt(o.now(), serviceMoment()))) {
                    throw new TripException.OperationNotAllowed(id, op,
                            "the window for changing answers has closed, or was never open");
                }
                this.bookingFields = require(bookingFields == null
                        ? java.util.Optional.<BookingFields>empty()
                        : bookingFields.answer(o.code(), o.participantIndex(), o.value()),
                        op, "no question '" + o.code() + "' was asked, or there is no such traveller");
                yield OperationOutcome.changed(id, op);
            }
            case ServiceOperation.SetPickupTime o -> setPickupTime(o);
            case ServiceOperation.AcknowledgePickupChange o -> acknowledgePickupChange(o);
        };
    }

    /** When the trip starts — what an amendment window is measured back from. */
    private java.time.LocalDateTime serviceMoment() {
        return schedule == null ? null : schedule.departureAt();
    }

    /**
     * Whether the trip's moment has passed, so an outcome can be recorded.
     *
     * <p><strong>By DAY, not by the departure clock.</strong> An operator reconciles the day's board as a day:
     * a morning boat and an evening cruise are both "today's trips", and refusing the evening one until 17:30
     * has gone by would mean the board can only ever be half-closed. The date being today or earlier is the
     * honest floor — it stops a trip being reported before its day, which is the only thing that would
     * actually be untrue.
     *
     * <p>A trip with no departure date is never deliverable. Saying it ran when nothing knows when it was due
     * is not a record, it is a guess.
     */
    private boolean momentHasPassed(java.time.LocalDateTime now) {
        java.time.LocalDate day = schedule == null ? null : schedule.departureDate();
        return day != null && now != null && !now.toLocalDate().isBefore(day);
    }

    /** Refuse to record an outcome for something that has not happened yet. */
    private void requireMomentPassed(java.time.LocalDateTime now, ServiceOperation op) {
        if (!momentHasPassed(now)) {
            throw new TripException.OperationNotAllowed(id, op, "it has not happened yet");
        }
    }

    /** Adopt what a value object handed back, or refuse in this kind's own words. */
    private <T> T require(java.util.Optional<T> moved, ServiceOperation op, String why) {
        return moved.orElseThrow(() -> new TripException.OperationNotAllowed(id, op, why));
    }

    /**
     * An excursion's collection time lives on the pickup that brings the customer to the meeting point, not on
     * the trip — so a trip with no pickup has no time to set, and says so rather than inventing a field.
     */
    private OperationOutcome setPickupTime(ServiceOperation.SetPickupTime op) {
        if (pickup == null) {
            throw new TripException.OperationNotAllowed(id, op, "no pickup was bought with this trip");
        }
        pickup.setPickupTime(op.time(), op.at(), op.note(), op.by());
        return OperationOutcome.changed(id, op);
    }

    /**
     * The moved collection time has been seen — same routing as {@code SetPickupTime}: the state lives on
     * the pickup. A time nobody moved acknowledges as "was already so", not as an error.
     */
    private OperationOutcome acknowledgePickupChange(ServiceOperation.AcknowledgePickupChange op) {
        if (pickup == null) {
            throw new TripException.OperationNotAllowed(id, op, "no pickup was bought with this trip");
        }
        return pickup.acknowledgePickupChange(op.at(), op.note(), op.by())
                ? OperationOutcome.changed(id, op)
                : OperationOutcome.unchanged(id, op);
    }

    // ── money ────────────────────────────────────────────────────────────────────────────────

    /**
     * Restate what this trip is worth.
     *
     * <p>Assignment and nothing else — which side moves, and to what, is {@link MoneyAdjustment}'s business.
     * The deltas go back up because the booking holds the totals across everything beneath it and cannot
     * recompute them from one trip: a transfer booking has several, each in its own currency.
     */
    public AdjustmentOutcome adjust(MoneyAdjustment adjustment) {
        Sales beforeSales = totalSales;
        Cost beforeCost = totalCost;
        switch (adjustment) {
            case MoneyAdjustment.SetSales a -> this.totalSales = beforeSales == null ? null : beforeSales.at(a.to());
            case MoneyAdjustment.Compensate a ->
                    this.totalSales = beforeSales == null ? null : beforeSales.reducedBy(a.amount());
            case MoneyAdjustment.SetCost a -> this.totalCost = beforeCost == null ? null : beforeCost.at(a.to());
            case MoneyAdjustment.ReduceCost a ->
                    this.totalCost = beforeCost == null ? null : beforeCost.reducedBy(a.amount());
        }
        return new AdjustmentOutcome(totalSales, totalCost,
                delta(beforeSales == null ? null : beforeSales.money(),
                        totalSales == null ? null : totalSales.money()),
                delta(beforeCost == null ? null : beforeCost.money(),
                        totalCost == null ? null : totalCost.money()));
    }

    /**
     * How far a figure moved — {@code null} when that side was untouched.
     *
     * <p>Null rather than zero on an untouched side, so a sales-only adjustment cannot write a spurious entry
     * into the cost history. A cross-currency move reports {@code null} too: the difference between fifty euros
     * and fifty pounds is not a number, and inventing one is how a total silently stops adding up.
     */
    private static com.example.demo.shared.domain.money.Money delta(
            com.example.demo.shared.domain.money.Money before, com.example.demo.shared.domain.money.Money after) {
        if (before == null || after == null || before.currency() != after.currency()) {
            return null;
        }
        return after.subtract(before);
    }

    /**
     * Move the meeting point.
     *
     * <p><strong>Refused while a pickup stands.</strong> A customer who bought one is collected from their
     * hotel and never goes to a meeting point, so changing theirs is at best meaningless and at worst a
     * message telling them to make their own way to a square. Cancel the pickup first, if that is really the
     * intent — that is a decision with money attached, and it should not happen as a side effect of an
     * address edit.
     *
     * <p>The snapshot is untouched, always. What the customer was shown when they bought it does not change
     * because the pier closed.
     */
    void changeMeetingPoint(MeetingPoint moved) {
        if (pickup != null && !pickup.isCancelled()) {
            throw new TripException.MeetingPointNotChangeable(id,
                    "the customer is being collected — cancel the pickup first if they are to meet the group");
        }
        if (moved == null || moved.isEmpty()) {
            throw new TripException.MeetingPointNotChangeable(id, "a meeting point needs somewhere to be");
        }
        this.meetingPoint = moved;
    }

    /** Whether the pickup may be dropped on its own — frozen with the excursion, not read live. */
    private boolean pickupIsRequired() {
        return excursionSnapshot != null
                && excursionSnapshot.pickupRequirement() == ExcursionSnapshot.PickupRequirement.REQUIRED;
    }

    // ── closure ──────────────────────────────────────────────────────────────────────────────

    /**
     * {@inheritDoc}
     *
     * <p>Two conditions, one per side, and both must hold. The customer must no longer be holding it —
     * {@code CONFIRMED} is the one state that says something is still owed to them, and every other is an
     * outcome. And the supplier must have accepted it, or nobody can say whether it was actually run.
     */
    @Override
    public void checkClosable(ClosureChecker checker) {
        if (customerState == null || customerState.isConfirmed()) {
            checker.require(id, ClosureRequirement.CUSTOMER_STILL_HOLDS);
        }
        if (supplierState == null || supplierState.status() != SupplierState.Status.ACCEPTED) {
            checker.require(id, ClosureRequirement.SUPPLIER_NOT_ACCEPTED);
        }
        if (supplierId() == null) {
            checker.require(id, ClosureRequirement.SUPPLIER_NOT_ASSIGNED);
        }
    }

    /** What the supplier is owed, in their own currency — never converted, never summed with another's. */
    public com.example.demo.shared.domain.money.Money costMoney() {
        return totalCost == null ? null : totalCost.money();
    }

    /** Who is owed for this service — {@code null} while nobody has been assigned. */
    public java.util.UUID supplierId() {
        return excursionRef == null ? null : excursionRef.supplierId();
    }

    // ── the review stamp ─────────────────────────────────────────────────────────────────────

    /**
     * The review module says the customer has reviewed this trip, overall {@code rating}. First write wins:
     * a review is submit-once, so a second call is a redelivery and changes nothing.
     */
    public void recordReview(int rating, Instant at) {
        if (reviewRating != null) {
            return;
        }
        this.reviewRating = rating;
        this.reviewedAt = at;
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────
    // What the query side renders about a trip. Reads only, and sales-only: the cost side, the supplier
    // conversation and the no-show record deliberately have no accessor here — a customer view must not be
    // able to reach them by accident.

    /** The trip's own identity — what events and finance key off. */
    public UUID id() {
        return id;
    }

    /** What this trip is and who runs it — id, slug, supplier. */
    public ExcursionRef excursionRef() {
        return excursionRef;
    }

    /** When it departs. */
    public Schedule schedule() {
        return schedule;
    }

    /** Who is travelling. */
    public Party party() {
        return party;
    }

    /** The pickup that brings them there — {@code null} when they make their own way. */
    public Pickup pickup() {
        return pickup;
    }

    /** The terms it can be cancelled under, frozen at sale. */
    public CancellationPolicy cancellationPolicy() {
        return cancellationPolicy;
    }

    /** The frozen questions and answers, with the rule for still changing them. */
    public BookingFields bookingFields() {
        return bookingFields;
    }

    /** The excursion as the customer saw it when they booked — {@code null} on pre-freeze bookings. */
    public ExcursionSnapshot excursionSnapshot() {
        return excursionSnapshot;
    }

    /** How the excursion's own price was built — the pickup is not in here. */
    public TripBreakdown tripBreakdown() {
        return tripBreakdown;
    }

    /** Where the customer is told to be, as it stands now — {@code null} where they are collected. */
    public MeetingPoint meetingPoint() {
        return meetingPoint;
    }

    /** What the customer pays for the whole trip — the excursion plus its pickup. */
    public Sales totalSales() {
        return totalSales;
    }

    /** The travel document. */

    /** How it was cancelled — {@code null} while it is not. */
    public Cancellation cancellation() {
        return cancellation;
    }

    /** Whether the trip currently stands in {@code status} with the customer. */
    public boolean inCustomerState(CustomerState.Status status) {
        return customerState != null && customerState.is(status);
    }

    /** Whether the customer currently holds this trip. */
    public boolean isConfirmed() {
        return inCustomerState(CustomerState.Status.CONFIRMED);
    }

    // ── the admin read surface ───────────────────────────────────────────────────────────────
    // The operator sees what the customer must not: the cost side, the supplier conversation, the
    // no-show record, the provenance. Reads only.

    /** How this trip came to be — first purchase or a change — who made it, and why. */
    public Origin origin() {
        return origin;
    }

    /** Where the trip stands with the customer, with the full stamp. */
    public CustomerState customerState() {
        return customerState;
    }

    /** Where the conversation with the supplier stands, with the full stamp. */
    public SupplierState supplierState() {
        return supplierState;
    }

    /** How the excursion is run — {@code SHARED} / {@code PRIVATE}; {@code null} on pre-freeze mints. */
    public ExcursionSnapshot.Kind excursionKind() {
        return excursionKind;
    }

    /** The order this trip was bought under. */
    public UUID orderId() {
        return orderId;
    }

    /** The order line it came from. */
    public UUID orderItemId() {
        return orderItemId;
    }

    /** What the customer paid when the trip was sold — the fixed point the standing figure moved from. */
    public Sales originalSales() {
        return originalSales;
    }

    /** What the suppliers were owed when the trip was sold — same fixed point, cost side. */
    public Cost originalCost() {
        return originalCost;
    }

    /** What the suppliers are owed for the whole trip, as things stand. */
    public Cost totalCost() {
        return totalCost;
    }

    /** What the customer pays for the excursion itself — the pickup not included. */
    public Sales tripSales() {
        return tripSales;
    }

    /** What the excursion supplier is owed for it. */
    public Cost tripCost() {
        return tripCost;
    }

    /** What was settled when the customer did not come — {@code null} while nobody said they didn't. */
    public NoShowRecord noShow() {
        return noShow;
    }

    /** The customer's overall rating once they reviewed the trip — {@code null} until then. */
    public Integer reviewRating() {
        return reviewRating;
    }

    /** When they reviewed it — {@code null} while nobody has. */
    public Instant reviewedAt() {
        return reviewedAt;
    }

    public static TripBuilder builder() {
        return new TripBuilder();
    }
}
