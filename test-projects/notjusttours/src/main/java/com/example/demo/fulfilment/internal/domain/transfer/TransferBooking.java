package com.example.demo.fulfilment.internal.domain.transfer;

import java.util.ArrayList;
import java.util.List;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationSettlement;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.RideEvent;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.internal.domain.money.MoneyAdjustment;
import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureChecker;
import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import java.util.UUID;
import com.example.demo.fulfilment.internal.domain.agreement.BookingState;
import java.time.Instant;
import java.time.LocalDateTime;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;

/**
 * The transfer kind of booking — only ever about getting somebody somewhere. What it has in common with every
 * kind is on {@code Booking}; what is here is only the rides.
 */
@Entity(name = "FulfilmentTransferBooking")
@DiscriminatorValue("TRANSFER")
public class TransferBooking extends Booking {

    // ── state ────────────────────────────────────────────────────────────────────────────────

    /** The drives this booking has held. */
    @Embedded
    Rides rides;

    /** Every ride the booking has held, oldest first, unmodifiable — the read surface. */
    public java.util.List<Ride> rides() {
        return rides == null ? java.util.List.of() : rides.all();
    }


    // ── kind ─────────────────────────────────────────────────────────────────────────────────

    @Override
    public BookingKind kind() {
        return BookingKind.TRANSFER;
    }

    /**
     * Whether every ride has run its course — the answer {@code ExcursionBooking} has always had and this kind
     * went without, which is why closing a transfer booking used to be unguarded.
     */
    public boolean canClose() {
        return closureCheck().isClosable();
    }

    /** What is outstanding across all the rides, naming each — see {@link ClosureChecker}. */
    public ClosureChecker closureCheck() {
        ClosureChecker checker = new ClosureChecker();
        if (rides != null) {
            rides.checkClosable(checker);
        }
        return checker;
    }

    // ── status ───────────────────────────────────────────────────────────────────────────────

    /** {@inheritDoc} */
    @Override
    public void open(Instant at, UUID operatorId) {
        boolean wasClosed = isIn(BookingState.Status.CLOSED);
        moveWorkTo(BookingState.Status.OPEN, at, null, operatorId);
        // See ExcursionBooking.open: announce only when the booking actually left CLOSED for OPEN.
        if (wasClosed && isIn(BookingState.Status.OPEN)) {
            announceReopened(at, operatorId);
        }
    }

    /** {@inheritDoc} — for a transfer, that is every ride having settled — one still standing keeps the booking open. */
    @Override
    public void close(Instant at, UUID operatorId) {
        if (!isIn(BookingState.Status.CLOSED) && !canClose()) {
            throw new BookingException.StatusChangeNotAllowed(referenceValue(), status(),
                    BookingState.Status.CLOSED, "a ride is still held, its company has not accepted it, "
                            + "or no company is assigned to it");
        }
        boolean wasClosed = isIn(BookingState.Status.CLOSED);
        moveWorkTo(BookingState.Status.CLOSED, at, null, operatorId);
        // See ExcursionBooking.close: a no-op announces nothing, and a BLOCKED booking refuses the move.
        if (!wasClosed && isIn(BookingState.Status.CLOSED)) {
            announceClosed(kind().name(), costLines(), at, operatorId);
        }
    }

    /**
     * One line per ride, each in its own company's currency.
     *
     * <p>Never summed into a booking figure: an outbound leg owed in euros and a return owed in pounds do not
     * add up, and the single number would be an exchange rate this module invented.
     */
    private java.util.List<FulfilmentEvent.CostLine> costLines() {
        if (rides == null) {
            return java.util.List.of();
        }
        return rides.all().stream()
                .map(ride -> new FulfilmentEvent.CostLine(ride.id(), ride.supplierId(), ride.costMoney()))
                .toList();
    }

    /** {@inheritDoc} */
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
     * <p>{@code serviceId} is load-bearing here, unlike on an excursion: a transfer booking holds several
     * rides that each settle on their own, so an unaddressed operation would have no meaning.
     */
    @Override
    public OperationOutcome operate(java.util.UUID serviceId, ServiceOperation op) {
        requireOperationalChangesAllowed();
        if (rides == null) {
            throw new BookingException.BookingNotFound(referenceValue(), "it holds no rides");
        }
        OperationOutcome outcome = rides.byId(serviceId)
                .orElseThrow(() -> new BookingException.BookingNotFound(referenceValue(),
                        "it holds no ride " + serviceId))
                .apply(op);
        publish(announcements(outcome));
        return outcome;
    }

    /**
     * The transfer-only counterpart of {@link #operate(java.util.UUID, ServiceOperation)} — same guards,
     * same addressing, but carrying a {@link RideOperation} no other kind could answer. Announces past the
     * ride's own guards, so a refused change (window shut, no flight on the ride) tells nobody.
     */
    public void operate(java.util.UUID rideId, RideOperation op) {
        requireOperationalChangesAllowed();
        if (rides == null) {
            throw new BookingException.BookingNotFound(referenceValue(), "it holds no rides");
        }
        rides.byId(rideId)
                .orElseThrow(() -> new BookingException.BookingNotFound(referenceValue(),
                        "it holds no ride " + rideId))
                .apply(op);
        publish(java.util.List.of(switch (op) {
            case RideOperation.ChangeFlight changed ->
                    new RideEvent.FlightChanged(referenceValue(), rideId, owner(), changed.at());
            case RideOperation.ChangeBookingForm changed ->
                    new RideEvent.BookingFormChanged(referenceValue(), rideId, owner(), changed.at());
        }));
    }

    /**
     * What the world hears about an operation.
     *
     * <p>Three announcements: an organised collection time — the pickup-details mail hangs off it, on
     * the first set AND every correction alike, and it is the RIDE's own fact (the booking's other rides
     * keep their own times) — a completed drive ({@code RideCompleted}, the trip twin's year-younger
     * sibling; nothing reacts yet, see the event), and the decided half of a no-show: an operator who
     * typed a refund figure created a debt, and {@code CustomerOwedMoney} is how credit hears about
     * every debt this module creates. Everything else stays silent, deliberately a method rather than a
     * gap: when {@code ServiceOperation} gains a case, the compiler stops at the routing table, and
     * whoever fixes it lands here next and has to decide what, if anything, to announce.
     */
    private java.util.List<Object> announcements(OperationOutcome outcome) {
        if (!outcome.changed()) {
            return java.util.List.of(); // nothing moved; announcing would say otherwise
        }
        if (outcome.applied() instanceof ServiceOperation.SetPickupTime set) {
            return rides.byId(outcome.serviceId())
                    .<java.util.List<Object>>map(ride -> java.util.List.of(
                            new com.example.demo.fulfilment.RideEvent.PickupTimeSet(
                                    referenceValue(), ride.id(), owner(),
                                    ride.date() == null || set.time() == null
                                            ? null
                                            : java.time.LocalDateTime.of(ride.date(), set.time()),
                                    ride.from() == null ? null : ride.from().name(),
                                    set.at())))
                    .orElseGet(java.util.List::of);
        }
        if (outcome.applied() instanceof ServiceOperation.Complete complete) {
            return java.util.List.of(new RideEvent.RideCompleted(
                    referenceValue(), bookingId(), outcome.serviceId(), owner(), complete.at()));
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
                    outcome.serviceId(),
                    rides.byId(outcome.serviceId()).map(ride -> ride.supplierId()).orElse(null),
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

    /**
     * {@inheritDoc}
     *
     * <p>The ride must be named: several settle under one booking, and adjusting the wrong one is a mistake nothing downstream could detect.
     */
    @Override
    public AdjustmentOutcome adjust(java.util.UUID serviceId, MoneyAdjustment adjustment) {
        requireOperationalChangesAllowed();
        AdjustmentOutcome outcome = (rides == null ? nothingToAdjust()
                : rides.byId(serviceId)
                        .orElseThrow(() -> new BookingException.BookingNotFound(referenceValue(),
                                "it holds no ride " + serviceId))
                        .adjust(adjustment));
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

    /** {@inheritDoc} — for a transfer that means every ride still standing, each with its own company. */
    @Override
    public void cancel(LocalDateTime now, CancellationRequest request) {
        requireOperationalChangesAllowed();
        if (isCancelled()) {
            return; // the agreement is already off; asking again changes nothing
        }
        if (rides == null) {
            return;
        }

        List<CancellationSettlement> settled = rides.cancelAllStanding(now, request);
        if (settled.isEmpty()) {
            return; // nothing was standing — there was nothing to call off
        }
        markCancelled();

        // One event per ride, never one for the booking. Each settles with its own company in its own
        // currency, so a whole-booking figure would be a sum of things that do not add up — the module's
        // oldest rule, and the reason there is no RideEvent for the booking as a whole.
        List<Object> events = new ArrayList<>();
        for (CancellationSettlement one : settled) {
            collectRideCancellationEvents(one, request, events);
        }

        publish(events);
    }

    /**
     * Drop ONE leg; the others stand — the difference that shapes the whole transfer side, finally with its
     * own entry. The ride runs the same guards and the same frozen-ladder settlement as it would under a
     * whole-booking cancellation; what differs is only what it means above: the agreement stays {@code LIVE},
     * because the customer still holds the rest of what they bought.
     *
     * @return whether anything was called off — {@code false} means the ride was already cancelled, and the
     *         first answer stands (it was announced then)
     */
    public boolean cancelRide(java.util.UUID rideId, LocalDateTime now, CancellationRequest request) {
        requireOperationalChangesAllowed();
        if (rides == null) {
            throw new BookingException.BookingNotFound(referenceValue(), "it holds no rides");
        }
        Ride ride = rides.byId(rideId)
                .orElseThrow(() -> new BookingException.BookingNotFound(referenceValue(),
                        "it holds no ride " + rideId));
        java.util.Optional<CancellationSettlement> settled = ride.cancel(now, request);
        if (settled.isEmpty()) {
            return false;
        }
        List<Object> events = new ArrayList<>();
        collectRideCancellationEvents(settled.get(), request, events);
        publish(events);
        return true;
    }

    /**
     * What the world hears about one settled ride: the cancellation record always, and the owed money only
     * when there is something to return — in that ride's own currency. This used to be a single booking-level
     * event built by summing the refunds, which found no figure when the currencies differed and then raised
     * NOTHING, so money was owed and nobody was told.
     */
    private void collectRideCancellationEvents(CancellationSettlement one, CancellationRequest request,
            List<Object> events) {
        events.add(new RideEvent.RideCancelled(referenceValue(), bookingId(), one.serviceId(), owner(),
                one.supplierId(), money(one.refund()), money(one.newSales()),
                money(one.supplierOwed()), money(one.supplierReleased()),
                one.supplierAlreadyInformed(), true,
                request.by(), role(request.byRole()), request.note(), request.at()));

        Money refund = money(one.refund());
        if (refund != null && refund.isPositive()) {
            events.add(new FulfilmentEvent.CustomerOwedMoney(Ids.newId(), referenceValue(), bookingId(),
                    orderId(), one.serviceId(), owner(), refund, creditShareOf(refund),
                    FulfilmentEvent.CustomerOwedMoney.Reason.RIDE_CANCELLATION,
                    request.by(), request.note(), request.at()));
        }
    }


    private static RideEvent.Role role(ActorRole role) {
        return role == null ? RideEvent.Role.SYSTEM : RideEvent.Role.valueOf(role.name());
    }

    private static Money money(Sales sales) {
        return sales == null ? null : sales.money();
    }

    private static Money money(Cost cost) {
        return cost == null ? null : cost.money();
    }

    // ── construction ─────────────────────────────────────────────────────────────────────────

    public static TransferBookingBuilder builder() {
        return new TransferBookingBuilder();
    }
}
