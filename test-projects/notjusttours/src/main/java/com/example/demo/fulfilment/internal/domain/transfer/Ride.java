package com.example.demo.fulfilment.internal.domain.transfer;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.money.Settlement;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationSettlement;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRules;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.money.MoneyAdjustment;
import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.fulfilment.RideException;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.fulfilment.internal.domain.operations.NoShowRecord;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureRequirement;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureReadiness;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureChecker;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.service.Origin;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.money.TransferBreakdown;
import com.example.demo.fulfilment.internal.domain.service.PickupTime;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One drive — from one place to another, on one date, by one company, at one price. Never edited: a change adds
 * a new ride that supersedes or replaces this one. Because it owns its supplier, its money and its fate, one
 * can be cancelled, replaced or declined without anything else needing to know.
 */
@Entity(name = "FulfilmentRide")
@Table(name = "fulfilment_rides", indexes = {
        @Index(name = "idx_fulf_rides_booking", columnList = "booking_id"),
        @Index(name = "idx_fulf_rides_date", columnList = "ride_date"),
        @Index(name = "idx_fulf_rides_supplier", columnList = "supplier_id"),
        @Index(name = "idx_fulf_rides_customer_status", columnList = "customer_status"),
        @Index(name = "idx_fulf_rides_supplier_status", columnList = "supplier_status")})
public class Ride implements ClosureReadiness {

    /** The ride's own identity — what a later ride names when it replaces this one. */
    @Id
    @Column(name = "id", nullable = false)
    UUID id;

    /**
     * Climbs by one on every change to this row and rejects concurrent edits — the same guard {@code Trip} has
     * carried since the baseline, which a ride went without because it had no mutators to protect. It is here
     * before the operations return rather than after, so no window exists where two operators can silently
     * overwrite each other.
     *
     * <p>Not {@code nullable = false}: {@code ddl-auto} would emit {@code ADD COLUMN ... NOT NULL} with no
     * default, which Postgres rejects on a populated table. {@code V26} adds it defaulted instead.
     */
    @Version
    @Column(name = "version")
    private long version;

    /**
     * The booking this ride belongs to — <strong>read-only</strong>, and only so the read side can ask a ride
     * about its own booking.
     *
     * <p>{@link Rides} owns the {@code booking_id} column and always will: rides are reached through the
     * aggregate, never loaded on their own to be changed. This mapping is {@code insertable = false,
     * updatable = false} for exactly that reason — it adds a way to <em>read</em> upwards without adding a
     * second writer of the same column. Without it the ops board could not filter rides by the things that
     * live on the booking (the reference, the customer, when it was sold), because a ride-rooted query has
     * nothing to join to.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", insertable = false, updatable = false)
    private TransferBooking booking;

    /** The priced route it was bought from, and the company driving it. */
    @Embedded
    RouteRef routeRef;

    /** How this ride came to be — first purchase or a change of another — who made it, and why. */
    @Embedded
    Origin origin;

    /** Where the ride stands with the customer. */
    @Embedded
    CustomerState customerState;

    /** Where the conversation with the driving company stands. Not a gate. */
    @Embedded
    SupplierState supplierState;

    /** The order this ride was bought under. */
    @Column(name = "order_id")
    UUID orderId;

    /** The order line it came from. */
    @Column(name = "order_item_id")
    UUID orderItemId;

    /** Which half of a round trip — {@code null} when the booking is one-way. */
    @Enumerated(EnumType.STRING)
    @Column(name = "direction", length = 16)
    Direction direction;

    /** Where they are collected — frozen as it read when sold. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "from_place")
    Place from;

    /** Where they are taken. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "to_place")
    Place to;

    /** The day of the drive. */
    @Column(name = "ride_date")
    LocalDate date;

    /** When they are collected — chosen at booking, unlike an excursion's pickup; moves when the flight does. */
    @Column(name = "pickup_time")
    LocalTime pickupTime;

    /**
     * The IANA zone {@link #date} + {@link #pickupTime} are wall time in — the pickup place's city's, frozen when
     * the leg was priced.
     *
     * <p>Without it a release-hours cutoff is measured against the wrong clock the moment a transfer runs anywhere
     * but Egypt. Nullable for rides sold before zones existed; {@link #zone()} reads those as the business's own,
     * which is the zone they were actually sold on.
     */
    @Column(name = "zone_id", length = 64)
    @org.hibernate.annotations.ColumnDefault("'Africa/Cairo'")
    String zoneId;

    /** Where that time stands. */
    @Embedded
    PickupTime pickupTimeState;

    /** The flight this ride is timed around — {@code null} when no flight is involved. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "flight_details")
    FlightDetails flightDetails;

    /**
     * The room the driver asks for at a hotel — frozen from the customer's answer. Not a flight fact, so it sits
     * beside {@link FlightDetails} rather than in it: a hotel-to-hotel drive has a room number and no flight.
     */
    @Column(name = "room_number", length = 64)
    String roomNumber;

    /** How many hours before departure the supplier releases the vehicle — drives the late-cancel cost. */
    @Column(name = "release_hours")
    Integer releaseHours;

    /** What they were promised to travel in — frozen. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vehicle")
    Vehicle vehicle;

    /** Who is travelling. */
    @Embedded
    Party party;

    /** The terms it can be cancelled under, frozen when it was sold. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cancellation_policy")
    CancellationPolicy cancellationPolicy;

    /** The questions this ride asked — room number and the like — and what was answered. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "booking_fields")
    BookingFields bookingFields;

    /** What the customer pays for this ride. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "net_sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "net_sales_eur", precision = 19, scale = 4))
    Sales sales;

    /** What the driving company is owed for it. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "cost_amount", precision = 19, scale = 4))
    Cost cost;

    /** How this ride's price was arrived at — one price for the whole party. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "breakdown")
    TransferBreakdown breakdown;

    /**
     * What was settled when the customer did not come — {@code null} while nobody has said they didn't.
     *
     * <p>Kept apart from {@link #cancellation} for the reason the excursion side keeps them apart: a
     * cancellation is a drive that never ran, a no-show is one where the car waited. One set of columns for
     * both would erase the difference that decides the money on both sides.
     */
    @Embedded
    private NoShowRecord noShow;

    /** How it was cancelled — {@code null} while it is not. */
    @Embedded
    Cancellation cancellation;




    /** Whether the ride currently stands in {@code status} with the customer. */
    public boolean inCustomerState(CustomerState.Status status) {
        return customerState != null && customerState.is(status);
    }

    /** Whether the customer currently holds this ride. */
    public boolean isConfirmed() {
        return inCustomerState(CustomerState.Status.CONFIRMED);
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────
    // What the query side renders about a drive. Reads only, and sales-only: the cost side, the supplier
    // conversation and the no-show record deliberately have no accessor here.

    /** The ride's own identity — how the per-ride cancel and amend routes address it. */
    public UUID id() {
        return id;
    }

    /** Which half of a round trip — {@code null} when the booking is one-way. */
    public Direction direction() {
        return direction;
    }

    /** The day of the drive. */
    public LocalDate date() {
        return date;
    }

    /** When they are collected — {@code null} on a drive timed by a flight that has not landed. */
    public LocalTime pickupTime() {
        return pickupTime;
    }

    /** Where they are collected — frozen as it read when sold. */
    public Place from() {
        return from;
    }

    /** Where they are taken. */
    public Place to() {
        return to;
    }

    /** What they were promised to travel in — frozen. */
    public Vehicle vehicle() {
        return vehicle;
    }

    /** The flight this ride is timed around — {@code null} when no flight is involved. */
    public FlightDetails flightDetails() {
        return flightDetails;
    }

    /** The room the driver asks for at a hotel — {@code null} elsewhere. */
    public String roomNumber() {
        return roomNumber;
    }

    /** Who is travelling. */
    public Party party() {
        return party;
    }

    /** The terms it can be cancelled under, frozen at sale. */
    public CancellationPolicy cancellationPolicy() {
        return cancellationPolicy;
    }

    /** The frozen questions and answers, with the rule for still changing them. */
    public BookingFields bookingFields() {
        return bookingFields;
    }

    /** What the customer pays for this ride, in its company's currency. */
    public Sales sales() {
        return sales;
    }

    /** The travel document. */

    /** How it was cancelled — {@code null} while it is not. */
    public Cancellation cancellation() {
        return cancellation;
    }

    // ── the admin read surface ───────────────────────────────────────────────────────────────
    // The operator sees what the customer must not: the cost side, the supplier conversation, the
    // no-show record, the provenance. Reads only.

    /**
     * The booking this ride belongs to — the read-only back-reference, surfaced for the ops board's
     * ride-rooted queries. Lazy: only callers inside an open session may touch it.
     */
    public TransferBooking booking() {
        return booking;
    }

    /** How this ride came to be — first purchase or a change — who made it, and why. */
    public Origin origin() {
        return origin;
    }

    /** Where the ride stands with the customer, with the full stamp. */
    public CustomerState customerState() {
        return customerState;
    }

    /** Where the conversation with the driving company stands, with the full stamp. */
    public SupplierState supplierState() {
        return supplierState;
    }

    /** Where the collection time stands — {@code null} where none was ever organised. */
    public PickupTime pickupTimeState() {
        return pickupTimeState;
    }

    /** The priced route it was bought from, and the company driving it. */
    public RouteRef routeRef() {
        return routeRef;
    }

    /** How many hours before departure the supplier releases the vehicle. */
    public Integer releaseHours() {
        return releaseHours;
    }

    /** What the driving company is owed for it, as things stand. */
    public Cost cost() {
        return cost;
    }

    /** How this ride's price was arrived at — one price for the whole party. */
    public TransferBreakdown breakdown() {
        return breakdown;
    }

    /** What was settled when the customer did not come — {@code null} while nobody said they didn't. */
    public NoShowRecord noShow() {
        return noShow;
    }

    /** The order this ride was bought under. */
    public UUID orderId() {
        return orderId;
    }

    /** The order line it came from. */
    public UUID orderItemId() {
        return orderItemId;
    }

    // ── operations ───────────────────────────────────────────────────────────────────────────

    /**
     * Apply an operation.
     *
     * <p><strong>A routing table, not logic.</strong> Every case is one line: ask the value object that owns
     * the state, adopt what it hands back, or refuse. Nothing here decides whether a move is legal — that is
     * the value object's table, and the value object is embedded by a trip too, so the rule exists once.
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
                this.noShow = NoShowRecord.of(o.at(), o.by(), o.role(), o.note(), sales, cost,
                        o.refundToCustomer(), o.stillOwedToSupplier());
                yield OperationOutcome.changed(id, op);
            }
            case ServiceOperation.AnswerBookingField o -> {
                if (o.role() == ActorRole.CUSTOMER && (bookingFields == null
                        || bookingFields.rule() == null
                        || !bookingFields.rule().allowsChangeAt(o.now(), serviceMoment()))) {
                    throw new RideException.OperationNotAllowed(id, op,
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

    /**
     * When this drive happens — what an amendment window is measured back from.
     *
     * <p>Deliberately not "the pickup time", because half the rides never have one. A drive TO an airport is
     * collected at an agreed hour and that hour is the answer. A drive FROM one is sold with no collection time
     * at all — nobody is collected at an hour chosen in advance when the thing being met is a flight — and its
     * moment is the LANDING. Only a ride with neither falls back to the day itself.
     *
     * <p>Reading a missing pickup time as "no moment" is what silently closed amendment windows before: the
     * change a delayed arrival most needs is its own flight, and the gate refused it for a drive three weeks
     * away.
     *
     * <p>Public because the read side must derive its gates from exactly what the domain enforces — the
     * customer view asking a different question about "when" is how a cancellable drive reads as closed.
     */
    public java.time.LocalDateTime serviceMoment() {
        if (date != null && pickupTime != null) {
            return date.atTime(pickupTime);
        }
        if (flightDetails != null && flightDetails.moment() != null) {
            return flightDetails.moment();
        }
        return date == null ? null : date.atStartOfDay();
    }

    /**
     * Whether the drive's moment has passed, so an outcome can be recorded.
     *
     * <p><strong>By the moment, not by the day</strong> — the opposite of a trip, and deliberately so. A drive
     * has a precise moment ({@link #serviceMoment}: its collection time, or the landing it is meeting), where
     * an excursion has a time slot and often no resolvable departure clock at all. Judging a ride by its day
     * would let an airport pickup be marked completed at breakfast for a flight landing at midnight.
     *
     * <p>A ride with no knowable moment is never deliverable, for the same reason a trip with no date is not.
     */
    private boolean momentHasPassed(java.time.LocalDateTime now) {
        java.time.LocalDateTime moment = serviceMoment();
        return moment != null && now != null && !now.isBefore(moment);
    }

    /** Refuse to record an outcome for something that has not happened yet. */
    private void requireMomentPassed(java.time.LocalDateTime now, ServiceOperation op) {
        if (!momentHasPassed(now)) {
            throw new RideException.OperationNotAllowed(id, op, "it has not happened yet");
        }
    }

    /**
     * Apply a transfer-only command — the ride-shaped counterpart of {@link #apply(ServiceOperation)}.
     *
     * <p>Both cases sit behind the same 12-hour window ({@link #requireChangeWindowOpen}): the drive's
     * logistics freeze half a day before it happens so the manifest the driver holds stops moving — unless
     * the office itself is correcting the record.
     */
    public void apply(RideOperation op) {
        requireChangeWindowOpen(op.now(), op.role(), op);
        switch (op) {
            case RideOperation.ChangeFlight o -> {
                if (flightDetails == null) {
                    throw new RideException.OperationNotAllowed(id, op,
                            "it involves no flight — only a drive from or to an airport has one");
                }
                // The SHAPE never moves: geography decided it at minting, and a rebooked flight is still
                // the flight to meet (or to beat). Only the facts inside it are restated.
                this.flightDetails = switch (flightDetails.kind()) {
                    case ARRIVAL -> new FlightDetails.Arrival(o.flightNumber(), o.airport(), o.flightMoment());
                    case DEPARTURE -> new FlightDetails.Departure(o.flightNumber(), o.airport(), o.flightMoment());
                };
            }
            case RideOperation.ChangeBookingForm o -> {
                if (bookingFields == null) {
                    throw new RideException.OperationNotAllowed(id, op, "it carries no booking form");
                }
                // All or nothing: every answer lands on a working copy, and the field moves only once the
                // whole form went through — a typo in line three cannot leave lines one and two half-saved.
                BookingFields changed = bookingFields;
                for (RideOperation.ChangeBookingForm.Answer answer : o.answers()) {
                    changed = changed.answer(answer.code(), answer.participantIndex(), answer.value())
                            .orElseThrow(() -> new RideException.OperationNotAllowed(id, op,
                                    "no question '" + answer.code()
                                            + "' was asked, or there is no such traveller"));
                }
                this.bookingFields = changed;
            }
        }
    }

    /**
     * The change window: everyone but the office loses the right to change a drive's logistics 12 hours
     * before its moment — the manifest the driver holds must stop moving. An {@code ADMIN} is never gated:
     * the airline moved the flight whether or not the window likes it, and a record kept wrong on principle
     * helps nobody. A ride with no knowable moment refuses too — a window nobody can measure is not open.
     */
    private void requireChangeWindowOpen(java.time.LocalDateTime now, ActorRole role, Object op) {
        if (role == ActorRole.ADMIN) {
            return;
        }
        java.time.LocalDateTime moment = serviceMoment();
        if (moment == null || now == null || now.isAfter(moment.minusHours(CHANGE_WINDOW_HOURS))) {
            throw new RideException.OperationNotAllowed(id, op,
                    "changes close " + CHANGE_WINDOW_HOURS + " hours before the drive — ask the office");
        }
    }

    /**
     * How long before the drive its logistics freeze for everyone but the office — the one figure the
     * customer view's amendment window must agree with, which is why it is public.
     */
    public static final int CHANGE_WINDOW_HOURS = 12;

    /** Adopt what a value object handed back, or refuse in this kind's own words. */
    private <T> T require(java.util.Optional<T> moved, ServiceOperation op, String why) {
        return moved.orElseThrow(() -> new RideException.OperationNotAllowed(id, op, why));
    }

    /**
     * A ride's collection time is its own — it was agreed when the drive was sold, unlike an excursion's
     * pickup, which is organised the evening before.
     */
    private OperationOutcome setPickupTime(ServiceOperation.SetPickupTime op) {
        this.pickupTime = op.time();
        this.pickupTimeState = pickupTimeState == null
                ? PickupTime.scheduled(op.at())
                : pickupTimeState.set(op.at(), op.note(), op.by());
        return OperationOutcome.changed(id, op);
    }

    /**
     * The moved collection time has been seen — unlike an excursion, the state lives on the ride itself. A
     * time nobody moved acknowledges as "was already so", not as an error.
     */
    private OperationOutcome acknowledgePickupChange(ServiceOperation.AcknowledgePickupChange op) {
        java.util.Optional<PickupTime> seen = pickupTimeState == null
                ? java.util.Optional.empty()
                : pickupTimeState.acknowledged(op.at(), op.note(), op.by());
        if (seen.isEmpty()) {
            return OperationOutcome.unchanged(id, op);
        }
        this.pickupTimeState = seen.get();
        return OperationOutcome.changed(id, op);
    }

    // ── money ────────────────────────────────────────────────────────────────────────────────

    /**
     * Restate what this ride is worth.
     *
     * <p>Assignment and nothing else — which side moves, and to what, is {@link MoneyAdjustment}'s business.
     * The deltas go back up because the booking holds the totals across everything beneath it and cannot
     * recompute them from one ride: a transfer booking has several, each in its own currency.
     */
    public AdjustmentOutcome adjust(MoneyAdjustment adjustment) {
        Sales beforeSales = sales;
        Cost beforeCost = cost;
        switch (adjustment) {
            case MoneyAdjustment.SetSales a -> this.sales = beforeSales == null ? null : beforeSales.at(a.to());
            case MoneyAdjustment.Compensate a ->
                    this.sales = beforeSales == null ? null : beforeSales.reducedBy(a.amount());
            case MoneyAdjustment.SetCost a -> this.cost = beforeCost == null ? null : beforeCost.at(a.to());
            case MoneyAdjustment.ReduceCost a ->
                    this.cost = beforeCost == null ? null : beforeCost.reducedBy(a.amount());
        }
        return new AdjustmentOutcome(sales, cost,
                delta(beforeSales == null ? null : beforeSales.money(),
                        sales == null ? null : sales.money()),
                delta(beforeCost == null ? null : beforeCost.money(),
                        cost == null ? null : cost.money()));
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

    // ── cancellation ─────────────────────────────────────────────────────────────────────────

    /**
     * Call this drive off.
     *
     * <p>Same three guards and the same arithmetic as a trip, reached through the same two classes — which is
     * the point of {@code CancellationRules} and {@code Settlement} existing. What differs is only what it
     * means afterwards: a cancelled trip ends its booking, a cancelled ride may leave three others standing.
     *
     * @return what it settled; empty when the ride was already cancelled and the first answer stands
     */
    public java.util.Optional<CancellationSettlement> cancel(LocalDateTime now, CancellationRequest request) {
        if (CancellationRules.alreadyCancelled(customerState)) {
            return java.util.Optional.empty();
        }
        if (!CancellationRules.stillHeld(customerState)) {
            throw new RideException.RideNotCancellable(id, customerState == null ? null : customerState.status());
        }
        if (CancellationRules.dayHasPassed(date, now)) {
            throw new RideException.RideAlreadyDriven(id, date);
        }

        // Decided terms settle exactly as stated; without them the frozen ladder answers, as it always has.
        // A decided settlement records no tier — a special condition follows none.
        Settlement settled = request.terms() != null
                ? Settlement.decided(sales, cost,
                        request.terms().refundFor(sales), request.terms().owedFor(cost))
                : Settlement.byPolicy(sales, cost,
                        CancellationRules.refundPercent(cancellationPolicy, now));
        java.util.UUID tierId = request.terms() != null || cancellationPolicy == null ? null
                : cancellationPolicy.tierFor(now).map(CancellationPolicy.Tier::id).orElse(null);

        this.cancellation = Cancellation.of(request.at(), request.by(), request.byRole(), request.reason(),
                request.note(), request.supplierNote(), tierId, request.refundBorneBySupplier(),
                settled.kept(), settled.owed(), settled.refunded(), settled.released());
        this.customerState = CustomerState.of(CustomerState.Status.CANCELLED, request.at(), request.note(),
                request.by());
        this.sales = settled.kept();
        this.cost = settled.owed();

        return java.util.Optional.of(new CancellationSettlement(id,
                routeRef == null ? null : routeRef.routeId(),
                routeRef == null ? null : routeRef.supplierId(),
                settled.kept(), settled.refunded(), settled.owed(), settled.released(),
                supplierState != null && supplierState.needsCancellationNotice()));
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
        return cost == null ? null : cost.money();
    }

    /** Who is owed for this service — {@code null} while nobody has been assigned. */
    public java.util.UUID supplierId() {
        return routeRef == null ? null : routeRef.supplierId();
    }

    // ── construction ─────────────────────────────────────────────────────────────────────────

    /** The zone this ride's date and pickup time are in; the business's own for rides sold before zones existed. */
    public java.time.ZoneId zone() {
        return zoneId == null
                ? com.example.demo.shared.domain.time.BusinessTime.ZONE
                : java.time.ZoneId.of(zoneId);
    }

    public static RideBuilder builder() {
        return new RideBuilder();
    }

    /** Which half of a return journey a ride is. */
    public enum Direction {

        /** The outward drive. */
        OUTBOUND,

        /** The drive home. */
        RETURN
    }

}
