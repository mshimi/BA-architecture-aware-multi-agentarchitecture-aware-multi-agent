package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.fulfilment.internal.domain.money.MoneyAdjustment;
import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.TripEvent;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureChecker;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingState;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationSettlement;

/**
 * The excursion kind of booking. What it has in common with every kind — the reference, the state, the money,
 * the notes — is on {@code Booking}; what is here is only the trip: exactly one, for the booking's whole life.
 * One Trip is one Booking — a change edits the trip in place and bumps its {@code @Version}; cancelling the
 * booking is what cancels the trip.
 */
@Entity(name = "FulfilmentExcursionBooking")
@DiscriminatorValue("EXCURSION")
public class ExcursionBooking extends Booking {

    // ── state ────────────────────────────────────────────────────────────────────────────────

    /** The one excursion this booking is for. */
    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id")
    Trip trip;

    /**
     * The one trip — the read surface. Lazy, so callers outside an open session get a proxy that fails on
     * first touch; the query side loads and maps inside one read-only transaction for exactly that reason.
     */
    public Trip trip() {
        return trip;
    }


    /**
     * Announce the trip's seats on its departure — the capacity fact beside {@code announceCreated}'s money
     * fact, called once by the minting factory with the frozen departure data only it holds. Registered here
     * so publication rides the same save as everything else.
     */
    public void announceTripBooked(UUID tripId, UUID excursionId, java.time.LocalDate departureDate,
                                   String timeSlot, int adults, int children, UUID orderItemId, Instant at) {
        registerEvent(new TripEvent.TripBooked(referenceValue(), bookingId(), tripId, excursionId,
                departureDate, timeSlot, adults, children, orderItemId, at));
    }



    // ── kind ─────────────────────────────────────────────────────────────────────────────────

    @Override
    public BookingKind kind() {
        return BookingKind.EXCURSION;
    }

    // ── status ───────────────────────────────────────────────────────────────────────────────

    /**
     * Whether the booking is settled enough to close — asked of the trip, since for an excursion the trip is
     * the whole of what sits beneath.
     *
     * <p>Two conditions, one per side of the trip, and both must hold:
     *
     * <ul>
     *   <li><strong>The customer must no longer be holding it.</strong> {@code CONFIRMED} is the one state
     *       that says something is still owed to them; every other state — delivered, not shown for, called
     *       off, superseded — is an outcome, and outcomes are what closing records.</li>
     *   <li><strong>The supplier must have accepted it.</strong> Anything earlier means the conversation was
     *       never finished, and a booking closed over a supplier who was only ever {@code SENT} to leaves
     *       nobody able to say whether the trip was actually run.</li>
     * </ul>
     *
     * <p>{@code DECLINED} therefore blocks closing too, which is deliberate: a declined trip that still ran
     * is a contradiction somebody has to resolve before the booking is put away.
     */
    public boolean canClose() {
        return closureCheck().isClosable();
    }

    /** What is outstanding, if anything — an operator gets the reason, not a bare no. */
    public ClosureChecker closureCheck() {
        ClosureChecker checker = new ClosureChecker();
        if (trip == null) {
            return checker;
        }
        trip.checkClosable(checker);
        return checker;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Only from {@code CLOSED}. A booking that is {@code BLOCKED} is frozen for good — money moved
     * against its figures — and one already {@code OPEN} has nothing to reopen.
     */
    @Override
    public void open(Instant at, UUID operatorId) {
        boolean wasClosed = isIn(BookingState.Status.CLOSED);
        moveWorkTo(BookingState.Status.OPEN, at, null, operatorId);
        // The mirror of close's announce guard: only when the booking actually left CLOSED for OPEN does
        // accounting have a closure to withdraw — a no-op or an unfreeze changed nothing it was told.
        if (wasClosed && isIn(BookingState.Status.OPEN)) {
            announceReopened(at, operatorId);
        }
    }

    /** {@inheritDoc} — for an excursion, that is the one trip having run, been missed, or been called off. */
    @Override
    public void close(Instant at, UUID operatorId) {
        if (!isIn(BookingState.Status.CLOSED) && !canClose()) {
            throw new BookingException.StatusChangeNotAllowed(referenceValue(), status(),
                    BookingState.Status.CLOSED,
                    "the trip is still held by the customer, the supplier has not accepted it, "
                            + "or no supplier is assigned to it");
        }
        boolean wasClosed = isIn(BookingState.Status.CLOSED);
        moveWorkTo(BookingState.Status.CLOSED, at, null, operatorId);
        // Only when it actually became closed: asking twice is a no-op, and a BLOCKED booking refuses the
        // move outright (the freeze is terminal), so neither announces a closure that did not happen.
        if (!wasClosed && isIn(BookingState.Status.CLOSED)) {
            announceClosed(kind().name(), costLines(), at, operatorId);
        }
    }

    /** What the trip's supplier is owed, in their currency — one line, since a trip is one service. */
    private java.util.List<FulfilmentEvent.CostLine> costLines() {
        if (trip == null) {
            return java.util.List.of();
        }
        // trip.id() — not the field: the lazy @OneToOne arrives as a proxy, whose fields stay null while
        // only method calls reach the real instance. The field read put a null serviceId on the wire once.
        return java.util.List.of(new FulfilmentEvent.CostLine(trip.id(), trip.supplierId(), trip.costMoney()));
    }

    /**
     * {@inheritDoc}
     *
     * <p>Only from {@code CLOSED}. Freezing an open booking would say nothing may move on a trip that is
     * still to be run, which is not a decision anyone should be able to take by hand.
     */
    @Override
    public void block(Instant at, UUID operatorId) {
        boolean wasBlocked = isIn(BookingState.Status.BLOCKED);
        moveWorkTo(BookingState.Status.BLOCKED, at, null, operatorId);
        if (!wasBlocked && isIn(BookingState.Status.BLOCKED)) {
            announceBlocked(at, operatorId);
        }
    }

    // ── operations ───────────────────────────────────────────────────────────────────────────

    /**
     * Do something to what sits beneath this booking.
     *
     * <p><strong>The only way in.</strong> A use case never reaches a trip or a ride to change it — it loads
     * the booking, calls this, and saves. That is not ceremony: {@code publish} only queues events, and it is
     * {@code BookingRepository.save} that drains the queue, so an operation applied anywhere else would move
     * the data and tell nobody. Keeping apply and announce in one method means there is no path that does one
     * without the other.
     *
     * <p>Refuses while the work is closed or frozen — an operation is work, and a closed booking has none.
     *
     * <p>{@code serviceId} is ignored here and named anyway: an excursion booking holds exactly one trip, so
     * there is nothing to address — but the caller does not know which kind it is holding, and a signature that
     * changed by kind would push that knowledge back out into every use case.
     */
    @Override
    public OperationOutcome operate(java.util.UUID serviceId, ServiceOperation op) {
        requireOperationalChangesAllowed();
        if (trip == null) {
            throw new BookingException.BookingNotFound(referenceValue(), "it holds no trip");
        }
        OperationOutcome outcome = trip.apply(op);
        publish(announcements(outcome));
        return outcome;
    }

    /**
     * What the world hears about an operation.
     *
     * <p>Three announcements, all customer-facing: a completion (the review invitation hangs off it),
     * an organised pickup time (the pickup-details mail — on the first set AND every correction alike),
     * and the decided half of a no-show — an operator who typed a refund figure created a debt, and
     * {@code CustomerOwedMoney} is how credit hears about every debt this module creates; without it the
     * refund existed only on the no-show record and nobody was ever made good.
     * Everything else stays silent, deliberately a method rather than a gap: when {@code ServiceOperation}
     * gains a case, the compiler stops at the routing table, and whoever fixes it lands here next and has to
     * decide what, if anything, to announce.
     */
    private java.util.List<Object> announcements(OperationOutcome outcome) {
        if (!outcome.changed()) {
            return java.util.List.of(); // nothing moved; announcing would say otherwise
        }
        if (outcome.applied() instanceof ServiceOperation.Complete complete) {
            return java.util.List.of(new com.example.demo.fulfilment.TripEvent.TripCompleted(
                    referenceValue(), id(), owner(), complete.at()));
        }
        if (outcome.applied() instanceof ServiceOperation.SetPickupTime set) {
            return java.util.List.of(new com.example.demo.fulfilment.TripEvent.PickupTimeSet(
                    referenceValue(), owner(), pickupMoment(set), pickupPointName(), set.at()));
        }
        if (outcome.applied() instanceof ServiceOperation.MarkNoShow noShow
                && noShow.refundToCustomer() != null && noShow.refundToCustomer().isPositive()) {
            return java.util.List.of(new FulfilmentEvent.CustomerOwedMoney(Ids.newId(), referenceValue(),
                    bookingId(), orderId(), outcome.serviceId(), owner(), noShow.refundToCustomer(),
                    creditShareOf(noShow.refundToCustomer()),
                    FulfilmentEvent.CustomerOwedMoney.Reason.NO_SHOW_REFUND,
                    noShow.by(), noShow.note(), noShow.at()));
        }
        if (outcome.applied() instanceof ServiceOperation.MoveSupplier moved) {
            return java.util.List.of(new FulfilmentEvent.SupplierStateMoved(referenceValue(), bookingId(),
                    outcome.serviceId(), trip.supplierId(),
                    FulfilmentEvent.SupplierStatus.valueOf(moved.to().name()), moved.at(), moved.by()));
        }
        if (outcome.applied() instanceof ServiceOperation.AnswerBookingField answered) {
            return java.util.List.of(new FulfilmentEvent.BookingFieldAnswered(referenceValue(),
                    outcome.serviceId(), answered.at()));
        }
        if (outcome.applied() instanceof ServiceOperation.AcknowledgePickupChange acknowledged) {
            return java.util.List.of(new FulfilmentEvent.PickupChangeAcknowledged(referenceValue(),
                    outcome.serviceId(), acknowledged.at()));
        }
        return java.util.List.of();
    }

    /** The collection moment the mail announces: the departure DAY at the organised hour — a wall time. */
    private java.time.LocalDateTime pickupMoment(ServiceOperation.SetPickupTime set) {
        if (set.time() == null || trip.schedule() == null || trip.schedule().departureDate() == null) {
            return null;
        }
        return java.time.LocalDateTime.of(trip.schedule().departureDate(), set.time());
    }

    /** The frozen pickup place's name, in every language it was sold in — null where none was recorded. */
    private com.example.demo.shared.domain.i18n.Translated<String> pickupPointName() {
        return trip.pickup() == null || trip.pickup().location() == null
                ? null
                : trip.pickup().location().name();
    }

    /**
     * {@inheritDoc}
     *
     * <p>One trip, so the totals and the trip's own figures move by the same amount — but they are still two fields and the booking still owns one of them.
     */
    @Override
    public AdjustmentOutcome adjust(java.util.UUID serviceId, MoneyAdjustment adjustment) {
        requireOperationalChangesAllowed();
        AdjustmentOutcome outcome = (trip == null
                ? nothingToAdjust()
                : trip.adjust(adjustment));
        absorb(outcome, adjustment);
        publish(moneyAnnouncements(serviceId, outcome, adjustment));
        return outcome;
    }

    /**
     * What the world hears when money on a service is restated.
     *
     * <p>Only a fall matters here. Sales going DOWN on a booking that is already paid means the customer is
     * owed the difference; sales going up means they owe us, which is a charge and not credit's business.
     * The supplier side moves nobody's money but ours.
     */
    private java.util.List<Object> moneyAnnouncements(java.util.UUID serviceId, AdjustmentOutcome outcome,
            MoneyAdjustment adjustment) {
        java.util.List<Object> events = new java.util.ArrayList<>();
        if (outcome.movedSales() || outcome.movedCost()) {
            // The restatement itself, whichever side moved — any debt to the customer travels separately below.
            events.add(new FulfilmentEvent.MoneyAdjusted(referenceValue(), serviceId,
                    outcome.movedSales(), outcome.movedCost(), adjustment.by(), adjustment.at()));
        }
        if (!outcome.movedSales() || !outcome.salesDelta().isNegative()) {
            return events;
        }
        Money owed = outcome.salesDelta().multiply(-1L);
        FulfilmentEvent.CustomerOwedMoney.Reason reason = switch (adjustment) {
            case MoneyAdjustment.Compensate ignored -> FulfilmentEvent.CustomerOwedMoney.Reason.COMPENSATION;
            case MoneyAdjustment.SetSales ignored -> FulfilmentEvent.CustomerOwedMoney.Reason.SALES_REDUCED;
            case MoneyAdjustment.SetCost c -> null;
            case MoneyAdjustment.ReduceCost r -> null;
        };
        if (reason == null) {
            return events;
        }
        events.add(new FulfilmentEvent.CustomerOwedMoney(Ids.newId(), referenceValue(),
                bookingId(), orderId(), serviceId, owner(), owed, creditShareOf(owed), reason,
                adjustment.by(), adjustment.reason(), adjustment.at()));
        return events;
    }

    /** Nothing beneath the booking to adjust — a shape that should be impossible, said out loud. */
    private AdjustmentOutcome nothingToAdjust() {
        throw new BookingException.BookingNotFound(referenceValue(), "it holds nothing to adjust");
    }

    // ── cancellation ─────────────────────────────────────────────────────────────────────────

    /**
     * {@inheritDoc} — for an excursion that means the one trip goes with the booking.
     *
     * <p>The trip works out the money; this decides what the world hears about it. Two events, not one: the
     * cancellation is a record of what happened and goes out always, while the credit is an instruction to
     * another module and goes out only when there is something to return. Folding them together would make
     * every listener interested in cancellations work out whether the money half applied to it.
     *
     * <p>Both are queued rather than sent — see {@code Booking.publish}. Nothing reaches a listener until this
     * booking goes back through {@code BookingRepository.save(...)}, which is what keeps the events and the
     * cancelled trip in one transaction: no credit is ever granted for a cancellation that failed to store.
     */
    @Override
    public void cancel(LocalDateTime now, CancellationRequest request) {
        requireOperationalChangesAllowed();
        if (isCancelled()) {
            return; // the agreement is already off; asking again changes nothing
        }

        Optional<CancellationSettlement> outcome = trip.cancelWholeTrip(now, request);
        if (outcome.isEmpty()) {
            return; // already cancelled — the first answer stands, and it was announced then
        }
        CancellationSettlement settled = outcome.get();
        markCancelled();

        List<Object> events = new ArrayList<>();
        events.add(new TripEvent.TripCancelled(referenceValue(), bookingId(), settled.serviceId(), owner(),
                settled.supplierId(), money(settled.refund()), money(settled.newSales()),
                money(settled.supplierOwed()), money(settled.supplierReleased()), false,
                settled.supplierAlreadyInformed(), true,
                request.by(), role(request.byRole()), request.note(), request.at()));

        // One trip is one booking, so cancelling it always ends the whole agreement — hence the refund is the
        // customer's to keep as credit. Zero and null both mean "nothing to return", and neither is announced.
        Money refund = money(settled.refund());
        if (refund != null && refund.isPositive()) {
            events.add(owed(settled.serviceId(), refund,
                    FulfilmentEvent.CustomerOwedMoney.Reason.CANCELLATION, request));
        }

        publish(events);
    }

    /**
     * Drop the hotel pickup and keep the excursion — the customer makes their own way to the meeting point.
     *
     * <p>On the booking rather than straight on the trip because of the first guard: whether the booking is
     * still open for work is the booking's own question, and a trip holds no reference to the booking above
     * it. Every other action already came through here; this one did not, which made it the single way to
     * change a closed or frozen booking.
     *
     * <p>The agreement is untouched — the trip stands and the customer still has what they bought, so the
     * booking stays {@code LIVE} and no cancellation event goes out. What moves is money: the trip's totals
     * shed the pickup's share, and the customer is owed whatever the frozen ladder still allowed on it.
     *
     * @return what the pickup settled; empty when none was bought, or it was already called off
     */
    public Optional<CancellationSettlement> cancelPickup(LocalDateTime now, CancellationRequest request) {
        requireOperationalChangesAllowed();
        if (trip == null) {
            return Optional.empty();
        }
        Optional<CancellationSettlement> settled = trip.cancelPickup(now, request);
        settled.filter(one -> one.refund() != null && one.refund().money() != null
                        && one.refund().money().isPositive())
                .ifPresent(one -> publish(List.of(owed(one.serviceId(), one.refund().money(),
                        FulfilmentEvent.CustomerOwedMoney.Reason.PICKUP_CANCELLATION, request))));
        return settled;
    }

    /**
     * Move where the group forms — the pier closed, the coach cannot reach the old square.
     *
     * <p>On the booking like every other action, so the {@code CLOSED} / {@code BLOCKED} guard applies. Named
     * rather than routed through {@code ServiceOperation} because a meeting point is peculiar to an excursion:
     * a ride has a from and a to, and a command every kind must answer for would need a case that only ever
     * throws.
     *
     * <p>Refused while a pickup stands — see {@code Trip.changeMeetingPoint}. Leaves the snapshot untouched:
     * what the customer was shown when they bought it does not change because the pier closed.
     */
    public void changeMeetingPoint(MeetingPoint moved) {
        requireOperationalChangesAllowed();
        if (trip == null) {
            throw new BookingException.BookingNotFound(referenceValue(), "it holds no trip");
        }
        trip.changeMeetingPoint(moved);
        // Announced only past the trip's guards: a refused change (a standing pickup, an empty point) must
        // not mail anyone. Self-stamped — the change carries no operator clock of its own.
        publish(java.util.List.of(new com.example.demo.fulfilment.TripEvent.MeetingPointChanged(
                referenceValue(), owner(), moved.description(), moved.address(), java.time.Instant.now())));
    }

    /** One debt to the customer, for one service. The {@code owedId} is what makes it grantable once. */
    private FulfilmentEvent.CustomerOwedMoney owed(UUID serviceId, Money amount,
            FulfilmentEvent.CustomerOwedMoney.Reason reason, CancellationRequest request) {
        return new FulfilmentEvent.CustomerOwedMoney(Ids.newId(), referenceValue(), bookingId(), orderId(),
                serviceId, owner(), amount, creditShareOf(amount), reason, request.by(), request.note(),
                request.at());
    }

    /** The two roles carry the same names; the events keep their own copy so the contract owns its vocabulary. */
    private static TripEvent.Role role(ActorRole role) {
        return role == null ? TripEvent.Role.SYSTEM : TripEvent.Role.valueOf(role.name());
    }

    private static Money money(Sales sales) {
        return sales == null ? null : sales.money();
    }

    private static Money money(Cost cost) {
        return cost == null ? null : cost.money();
    }

    // ── construction ─────────────────────────────────────────────────────────────────────────

    public static ExcursionBookingBuilder builder() {
        return new ExcursionBookingBuilder();
    }
}
