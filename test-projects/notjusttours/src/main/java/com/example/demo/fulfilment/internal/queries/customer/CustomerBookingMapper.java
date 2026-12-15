package com.example.demo.fulfilment.internal.queries.customer;

import com.example.demo.fulfilment.internal.application.factory.ExcursionSnapshotAssembler;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.Payment;
import com.example.demo.fulfilment.internal.domain.agreement.PaymentState;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionSnapshot;
import com.example.demo.fulfilment.internal.domain.excursion.Pickup;
import com.example.demo.fulfilment.internal.domain.excursion.Schedule;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.excursion.TripBreakdown;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.MarkedUpPrice;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.transfer.FlightDetails;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.fulfilment.internal.domain.transfer.Vehicle;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.time.BusinessTime;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * Derives the customer's {@link BookingView} from the aggregate — every judgement the frontend must not make
 * is made here, against the clock:
 *
 * <ul>
 *   <li><strong>Status is the customer's truth.</strong> A no-show reads {@code CONFIRMED} — the customer is
 *       never told the system recorded one; only the actions close (the service is not confirmed internally,
 *       so nothing is cancellable or amendable).</li>
 *   <li><strong>Capabilities are decided, not described.</strong> {@code allowed} folds in everything: the
 *       agreement still standing, work on the booking still open, the service still held, the moment not
 *       passed. The refund preview is computed with the same tier math the actual cancellation would use.</li>
 *   <li><strong>Sales only.</strong> Costs, margins, supplier states and admin notes never pass this class —
 *       the domain's read surface does not even expose them to it. A cancellation's settlement is read on its
 *       sales side alone: what was kept, what came back, and the tier that decided it are the customer's own
 *       money; who bears the refund and what the supplier keeps are not.</li>
 * </ul>
 */
@Component("fulfilmentCustomerBookingMapper")
class CustomerBookingMapper {

    private final Clock clock;
    private final ExcursionSnapshotAssembler snapshots;

    CustomerBookingMapper(Clock clock, ExcursionSnapshotAssembler snapshots) {
        this.clock = clock;
        this.snapshots = snapshots;
    }

    /** The customer view of the booking — null when the kind has no customer surface yet. */
    BookingView toView(Booking booking) {
        if (booking instanceof ExcursionBooking excursion) {
            return excursionView(excursion);
        }
        if (booking instanceof TransferBooking transfer) {
            return transferView(transfer);
        }
        return null;
    }

    /** The list card — same truth rules, card-sized; null when the kind has no customer surface yet. */
    BookingSummaryView toSummary(Booking booking) {
        if (booking instanceof ExcursionBooking excursion) {
            return excursionSummary(excursion);
        }
        if (booking instanceof TransferBooking transfer) {
            return transferSummary(transfer);
        }
        return null;
    }

    private BookingSummaryView excursionSummary(ExcursionBooking booking) {
        Trip trip = booking.trip();
        Schedule schedule = trip.schedule();
        ExcursionSnapshot snapshot = effectiveSnapshot(trip);
        Pickup pickup = trip.pickup();
        // The card answers "where must I be" without a click: the standing pickup (hotel + announced time),
        // or the meeting point when the customer makes their own way. Same source facts as the detail view.
        boolean pickupStanding = pickup != null && !pickup.isCancelled();
        Place pickupLocation = pickupStanding ? pickup.location() : null;
        BookingView.MeetingPointView meetingPoint = meetingPoint(trip, snapshot);
        BookingView.PaymentSummaryView payment = paymentSummary(booking);
        return new BookingSummaryView.ExcursionBookingSummaryView(
                booking.referenceValue(),
                bookingStatus(booking, List.of(status(trip))),
                booking.createdAt(),
                payment.paid(),
                snapshot == null ? null : snapshot.title(),
                snapshot == null ? null : snapshot.coverImageId(),
                snapshot == null ? null : snapshot.cityName(),
                schedule == null ? null : schedule.departureDate(),
                schedule == null ? null : schedule.timeSlot(),
                party(trip.party()),
                pickupStanding,
                pickupStanding
                        ? new BookingSummaryView.PickupSummaryView(
                                pickupLocation == null ? null : pickupLocation.name(),
                                pickup.pickupTime(),
                                pickup.timeAnnounced())
                        : null,
                pickupStanding ? null : meetingPoint,
                cancelled(booking, closing(trip)),
                refunded(payment));
    }

    private BookingSummaryView transferSummary(TransferBooking booking) {
        List<Ride> rides = booking.rides();
        return new BookingSummaryView.TransferBookingSummaryView(
                booking.referenceValue(),
                bookingStatus(booking, rides.stream().map(this::status).toList()),
                booking.createdAt(),
                paymentSummary(booking).paid(),
                rides.stream().anyMatch(ride -> ride.direction() != null)
                        ? BookingView.TransferKind.ROUND_TRIP
                        : BookingView.TransferKind.ONE_WAY,
                rides.isEmpty() ? null : party(rides.getFirst().party()),
                java.util.stream.IntStream.range(0, rides.size())
                        .mapToObj(index -> rideSummary(index, rides.get(index)))
                        .toList());
    }

    private BookingSummaryView.RideSummaryView rideSummary(int legIndex, Ride ride) {
        return new BookingSummaryView.RideSummaryView(
                legIndex,
                ride.direction() == null ? null : BookingView.RideDirection.valueOf(ride.direction().name()),
                ride.date(),
                ride.pickupTime(),
                ride.from() == null ? null : ride.from().name(),
                ride.to() == null ? null : ride.to().name(),
                ride.vehicle() == null ? null : ride.vehicle().category(),
                status(ride));
    }

    // ── the excursion kind ───────────────────────────────────────────────────────────────────

    private BookingView excursionView(ExcursionBooking booking) {
        LocalDateTime now = BusinessTime.now(clock);
        Trip trip = booking.trip();
        Schedule schedule = trip.schedule();
        LocalDateTime departureAt = schedule == null ? null : schedule.departureAt();

        boolean cancellable = actionable(booking) && trip.isConfirmed() && isAhead(departureAt, now);
        BookingView.CancellationOptionView cancellation = cancellationOption(cancellable,
                trip.cancellationPolicy(), now, trip.totalSales());

        return new BookingView.ExcursionBookingView(
                booking.referenceValue(),
                bookingStatus(booking, List.of(status(trip))),
                booking.createdAt(),
                paymentSummary(booking),
                excursion(trip),
                schedule == null ? null : schedule.departureDate(),
                schedule == null ? null : schedule.timeSlot(),
                departureAt,
                party(trip.party()),
                pickup(booking, trip, now),
                priceLines(trip),
                travellerDetails(trip.bookingFields(), trip.party(),
                        amendment(trip.bookingFields(), actionable(booking) && trip.isConfirmed(),
                                departureAt, now)),
                cancellation,
                cancelled(booking, closing(trip)));
    }

    private BookingView.ExcursionView excursion(Trip trip) {
        ExcursionSnapshot snapshot = effectiveSnapshot(trip);
        return new BookingView.ExcursionView(
                trip.excursionRef() == null ? null : trip.excursionRef().excursionId(),
                trip.excursionRef() == null ? null : trip.excursionRef().slug(),
                snapshot == null ? null : snapshot.title(),
                snapshot == null ? null : snapshot.shortDescription(),
                snapshot == null || snapshot.kind() == null ? null
                        : BookingView.ExcursionKind.valueOf(snapshot.kind().name()),
                snapshot == null ? null : snapshot.durationMinutes(),
                snapshot == null ? null : snapshot.coverImageId(),
                snapshot == null ? null : snapshot.cityName(),
                snapshot == null ? null : snapshot.countryName(),
                snapshot == null ? List.of() : snapshot.itinerary().stream()
                        .map(step -> new BookingView.ItineraryStepView(step.title(), step.description()))
                        .toList(),
                meetingPoint(trip, snapshot));
    }

    /**
     * Where to actually go: the trip's own (movable) meeting point when one stands, else the frozen
     * snapshot's — the pre-freeze shape, where only the snapshot had one.
     */
    private BookingView.MeetingPointView meetingPoint(Trip trip, ExcursionSnapshot snapshot) {
        if (trip.meetingPoint() != null && !trip.meetingPoint().isEmpty()) {
            return new BookingView.MeetingPointView(trip.meetingPoint().description(),
                    trip.meetingPoint().address());
        }
        if (snapshot == null
                || (snapshot.meetingPointDescription() == null && snapshot.meetingPointAddress() == null)) {
            return null;
        }
        return new BookingView.MeetingPointView(snapshot.meetingPointDescription(),
                snapshot.meetingPointAddress());
    }

    private BookingView.PickupView pickup(ExcursionBooking booking, Trip trip, LocalDateTime now) {
        Pickup pickup = trip.pickup();
        if (pickup == null) {
            return null;
        }
        Place location = pickup.location();
        Schedule schedule = trip.schedule();
        LocalDateTime departureAt = schedule == null ? null : schedule.departureAt();
        // Mirrors Trip.cancelPickup exactly: standing trip and pickup, moment ahead — and never on a pickup
        // the excursion requires, which the domain refuses to drop on its own.
        boolean cancellable = actionable(booking) && trip.isConfirmed() && !pickup.isCancelled()
                && !pickupRequired(trip) && isAhead(departureAt, now);
        return new BookingView.PickupView(
                pickup.isCancelled() ? BookingView.PickupStatus.CANCELLED : BookingView.PickupStatus.INCLUDED,
                location == null ? null : location.name(),
                location == null || location.type() == null ? null
                        : BookingView.PlaceKind.valueOf(location.type().name()),
                pickup.pickupTime(),
                pickup.timeAnnounced(),
                moneyOf(pickup.sales()),
                cancellationOption(cancellable, trip.cancellationPolicy(), now, pickup.sales()));
    }

    /** Whether the pickup is part of the excursion and cannot be dropped alone — frozen at sale. */
    private boolean pickupRequired(Trip trip) {
        return trip.excursionSnapshot() != null
                && trip.excursionSnapshot().pickupRequirement() == ExcursionSnapshot.PickupRequirement.REQUIRED;
    }

    /**
     * The price lines a CUSTOMER may see — and only those the customer's own currency can express.
     *
     * {@link TripBreakdown} is denominated in the SUPPLIER's currency: its lines are {@link MarkedUpPrice}s, and
     * {@code sales = cost + markup} keeps whatever currency the cost was in. That is the right shape for the
     * money we owe a supplier; it is the wrong shape to hand a customer. A booking charged USD 29.16 was showing
     * its adult line as "EGP 1,275.00" — the supplier's figure, in the supplier's currency, presented as if it
     * were the price paid. Right number, wrong money, and a supplier cost basis the customer should never see.
     *
     * So each line is emitted only when its currency IS the currency the customer was charged in ({@link Sales},
     * "the currency the customer was charged in"). Pickup carries a real {@code Sales} and passes; the pax and
     * offer lines, being cost-denominated, drop out whenever supplier and customer currencies differ — the
     * customer keeps the totals and refunds, which are theirs, and sees no figure we cannot honestly label.
     *
     * Converting here was the alternative and is rejected: a booking is frozen at sale, and a read-time FX rate
     * would make yesterday's receipt disagree with today's. Restoring a per-pax breakdown properly means
     * freezing one in the customer's currency at sale time, next to the sales totals that already are.
     */
    private List<BookingView.PriceLineView> priceLines(Trip trip) {
        Money chargedMoney = trip.totalSales() == null ? null : trip.totalSales().money();
        Currency charged = chargedMoney == null ? null : chargedMoney.currency();
        TripBreakdown breakdown = trip.tripBreakdown();
        List<BookingView.PriceLineView> lines = new ArrayList<>();
        if (breakdown != null && !breakdown.paxLines().isEmpty()) {
            if (isCharged(firstSales(breakdown), charged)) {
                // Supplier and customer billed in the same currency: the frozen lines already ARE the
                // customer's, so they pass through untouched — offer included.
                for (TripBreakdown.PaxLine pax : breakdown.paxLines()) {
                    Money sales = pax.price() == null ? null : pax.price().sales();
                    if (isCharged(sales, charged)) {
                        lines.add(new BookingView.PriceLineView(
                                BookingView.LineKind.valueOf(pax.type().name()), pax.age(), money(sales)));
                    }
                }
                if (breakdown.offer() != null && isCharged(breakdown.offer().sales(), charged)) {
                    Money saving = breakdown.offer().sales();
                    lines.add(new BookingView.PriceLineView(BookingView.LineKind.OFFER, null,
                            new BookingView.MoneyView(saving.amount().negate(), saving.currency().name())));
                }
            } else {
                lines.addAll(restated(breakdown, trip.tripSales()));
            }
        }
        Pickup pickup = trip.pickup();
        if (pickup != null && pickup.sales() != null) {
            lines.add(new BookingView.PriceLineView(BookingView.LineKind.PICKUP, null,
                    moneyOf(pickup.sales())));
        }
        return lines;
    }

    /**
     * The pax lines restated in the currency the customer was charged in.
     *
     * No conversion happens here and no rate is looked up. {@code tripSales} ("what the customer pays for the
     * excursion itself") and {@code breakdown.total} ("what the customer pays for the excursion — the lines less
     * the offer") are the SAME quantity in two currencies, both frozen at sale. So the sales figure is simply
     * apportioned across the lines in the proportions they already hold, with {@link Money#allocate(int...)} —
     * which exists precisely so split parts sum back to the whole instead of each drifting a minor unit.
     *
     * The offer is not re-listed in this branch: {@code tripSales} is already net of it, so a separate saving
     * line would subtract it twice. The lines therefore add up to exactly what was charged for the excursion.
     */
    private List<BookingView.PriceLineView> restated(TripBreakdown breakdown, Sales tripSales) {
        if (tripSales == null || tripSales.money() == null) {
            return List.of();
        }
        List<TripBreakdown.PaxLine> pax = breakdown.paxLines();
        int[] weights = new int[pax.size()];
        for (int i = 0; i < pax.size(); i++) {
            Money sales = pax.get(i).price() == null ? null : pax.get(i).price().sales();
            weights[i] = sales == null ? 0 : minorUnits(sales);
        }
        if (Arrays.stream(weights).sum() <= 0) {
            // Nothing to apportion by (an unpriced or fully discounted breakdown) — say nothing rather than guess.
            return List.of();
        }
        Money[] shares = tripSales.money().allocate(weights);
        List<BookingView.PriceLineView> restated = new ArrayList<>(pax.size());
        for (int i = 0; i < pax.size(); i++) {
            restated.add(new BookingView.PriceLineView(
                    BookingView.LineKind.valueOf(pax.get(i).type().name()), pax.get(i).age(), money(shares[i])));
        }
        return restated;
    }

    /** A line's weight for apportionment: its amount in minor units, never negative. */
    private static int minorUnits(Money money) {
        BigDecimal units = money.amount().movePointRight(money.currency().fractionDigits());
        return units.signum() <= 0 ? 0 : units.intValue();
    }

    /** The first frozen pax price — tells which currency the breakdown is denominated in. */
    private static Money firstSales(TripBreakdown breakdown) {
        return breakdown.paxLines().stream()
                .map(TripBreakdown.PaxLine::price).filter(Objects::nonNull)
                .map(MarkedUpPrice::sales).filter(Objects::nonNull)
                .findFirst().orElse(null);
    }

    /** Whether this money is denominated in the currency the customer was actually charged in. */
    private static boolean isCharged(Money money, Currency charged) {
        return money != null && charged != null && money.currency() == charged;
    }

    // ── the transfer kind ────────────────────────────────────────────────────────────────────

    private BookingView transferView(TransferBooking booking) {
        LocalDateTime now = BusinessTime.now(clock);
        List<Ride> rides = booking.rides();

        List<BookingView.RideView> rideViews = rides.stream()
                .map(ride -> rideView(booking, ride, now))
                .toList();

        return new BookingView.TransferBookingView(
                booking.referenceValue(),
                bookingStatus(booking, rides.stream().map(this::status).toList()),
                booking.createdAt(),
                paymentSummary(booking),
                rides.stream().anyMatch(ride -> ride.direction() != null)
                        ? BookingView.TransferKind.ROUND_TRIP
                        : BookingView.TransferKind.ONE_WAY,
                rides.isEmpty() ? null : party(rides.getFirst().party()),
                rideViews,
                wholeTransferCancellation(booking, rides, rideViews),
                cancelled(booking, closing(rides)));
    }

    private BookingView.RideView rideView(TransferBooking booking, Ride ride, LocalDateTime now) {
        // The ride's own moment, not its pickup time: an airport pickup has no collection time until the
        // flight lands, and reading that as "no moment" told the customer their drive could not be cancelled
        // at all — the view derives its gates from exactly what the domain enforces, so it has to ask the
        // same question the domain does.
        LocalDateTime moment = ride.serviceMoment();
        boolean cancellable = actionable(booking) && ride.isConfirmed() && isAhead(moment, now);
        return new BookingView.RideView(
                ride.id(),
                status(ride),
                ride.direction() == null ? null : BookingView.RideDirection.valueOf(ride.direction().name()),
                ride.date(),
                ride.pickupTime(),
                place(ride.from()),
                place(ride.to()),
                vehicle(ride.vehicle()),
                flight(ride.flightDetails()),
                ride.roomNumber(),
                moneyOf(ride.sales()),
                // The leg-logistics codes (transfer.leg*.*) are stripped: the flight, the room and the
                // collection time were lifted into their typed places at minting, each with its own edit
                // path — showing the raw answers beside them is the same fact twice, free to diverge. And a
                // ride's amendment window is the fixed change window the write path enforces, not the frozen
                // rule (which a transfer never carries).
                rideDetails(ride.bookingFields(), ride.party(),
                        rideAmendment(actionable(booking) && ride.isConfirmed(), moment, now)),
                cancellationOption(cancellable, ride.cancellationPolicy(), now, ride.sales()));
    }

    /**
     * Cancelling everything at once: allowed while the agreement stands, the work is open and anything is
     * still held. The preview sums the per-ride previews only when they share one currency — money in
     * different currencies is never summed, the per-ride blocks carry the honest figures. No booking-level
     * ladder for the same reason.
     */
    private BookingView.CancellationOptionView wholeTransferCancellation(TransferBooking booking,
            List<Ride> rides, List<BookingView.RideView> rideViews) {
        boolean allowed = actionable(booking) && rides.stream().anyMatch(Ride::isConfirmed);
        if (!allowed) {
            return new BookingView.CancellationOptionView(false, null, null, List.of());
        }

        // One confirmed ride means cancelling the booking IS cancelling that ride — so the booking-level
        // card gets the ride's whole option (the ladder resolved to moments, the free window, the preview)
        // instead of the stripped aggregate below, and the page reads like an excursion's. The aggregate
        // exists only for the case it was built for: several rides whose terms cannot be summed honestly.
        List<Integer> confirmed = new ArrayList<>();
        for (int i = 0; i < rides.size(); i++) {
            if (rides.get(i).isConfirmed()) {
                confirmed.add(i);
            }
        }
        if (confirmed.size() == 1) {
            BookingView.CancellationOptionView only = rideViews.get(confirmed.getFirst()).cancellation();
            if (only != null) {
                return only;
            }
        }
        List<BookingView.RefundPreviewView> previews = rideViews.stream()
                .map(BookingView.RideView::cancellation)
                .filter(Objects::nonNull)
                .map(BookingView.CancellationOptionView::refundIfCancelledNow)
                .filter(Objects::nonNull)
                .toList();
        BookingView.RefundPreviewView total = null;
        if (!previews.isEmpty()
                && previews.stream().map(p -> p.amount().currency()).distinct().count() == 1) {
            total = new BookingView.RefundPreviewView(new BookingView.MoneyView(
                    previews.stream().map(p -> p.amount().amount()).reduce(BigDecimal.ZERO, BigDecimal::add),
                    previews.getFirst().amount().currency()), null);
        }
        return new BookingView.CancellationOptionView(true, null, total, List.of());
    }

    /**
     * The frozen snapshot — or, for a booking minted before the freeze pass existed (its frozen copy is forever
     * null), the live catalog state as a read-time stand-in. The stand-in is never written back, and an
     * excursion that has since gone off-line degrades to the frozen reference exactly as before.
     */
    private ExcursionSnapshot effectiveSnapshot(Trip trip) {
        ExcursionSnapshot frozen = trip.excursionSnapshot();
        if (frozen != null) {
            return frozen;
        }
        UUID excursionId = trip.excursionRef() == null ? null : trip.excursionRef().excursionId();
        return snapshots.assemble(excursionId, clock.instant()).orElse(null);
    }

    // ── shared derivations ───────────────────────────────────────────────────────────────────

    /**
     * Whether anything may still be done to this booking at all: the agreement stands, and the work is
     * neither closed nor frozen. The write side's own two gates, asked without provoking the refusal.
     */
    private boolean actionable(Booking booking) {
        return !booking.isCancelled() && booking.operationalChangesAllowed();
    }

    /**
     * The customer's truth about one service. A {@code NO_SHOW} deliberately reads {@code CONFIRMED} — whether
     * the system recorded a no-show is not the customer's business; the actions close on their own because the
     * service is no longer internally confirmed.
     */
    private BookingView.Status status(Trip trip) {
        if (trip.inCustomerState(CustomerState.Status.CANCELLED)) {
            return BookingView.Status.CANCELLED;
        }
        if (trip.inCustomerState(CustomerState.Status.COMPLETED)) {
            return BookingView.Status.COMPLETED;
        }
        return BookingView.Status.CONFIRMED;
    }

    private BookingView.Status status(Ride ride) {
        if (ride.inCustomerState(CustomerState.Status.CANCELLED)) {
            return BookingView.Status.CANCELLED;
        }
        if (ride.inCustomerState(CustomerState.Status.COMPLETED)) {
            return BookingView.Status.COMPLETED;
        }
        return BookingView.Status.CONFIRMED;
    }

    /** Cancelled when the agreement is; completed when everything still standing ran; confirmed otherwise. */
    private BookingView.Status bookingStatus(Booking booking, List<BookingView.Status> services) {
        if (booking.isCancelled()) {
            return BookingView.Status.CANCELLED;
        }
        List<BookingView.Status> standing = services.stream()
                .filter(status -> status != BookingView.Status.CANCELLED)
                .toList();
        if (!standing.isEmpty() && standing.stream().allMatch(s -> s == BookingView.Status.COMPLETED)) {
            return BookingView.Status.COMPLETED;
        }
        return BookingView.Status.CONFIRMED;
    }

    /**
     * What the customer is told about a cancellation that already happened — null while the agreement stands.
     * Reads the frozen records, never the live policy: the reason is a fact about what was decided, and the
     * settlement is the money as it was actually kept and returned.
     *
     * <p>The reason is withheld when the customer cancelled it themselves. Telling someone why they did
     * something they did is noise at best; the reason exists so we can explain <em>our</em> decisions —
     * weather, a supplier who could not run it, too few travellers. The date still travels either way, and
     * the note never does: it is written for colleagues, not for the person it is about.
     *
     * @param closing the records whose settlement ended the booking, oldest first — the trip's for an
     *                excursion, every cancelled ride's for a transfer; the oldest speaks for when and why
     */
    private BookingView.CancelledView cancelled(Booking booking, List<Settled> closing) {
        if (!booking.isCancelled()) {
            return null;
        }
        Cancellation first = closing.isEmpty() ? null : closing.getFirst().record();
        java.time.Instant at = first == null ? null : first.cancelledAt();
        boolean theirOwnDoing = first != null && first.cancelledByRole() == ActorRole.CUSTOMER;
        BookingView.CancellationReason reason = first == null || first.reason() == null || theirOwnDoing
                ? null
                : BookingView.CancellationReason.valueOf(first.reason().name());
        BookingView.SettlementView settlement = settlement(closing);
        return at == null && reason == null && settlement == null ? null
                : new BookingView.CancelledView(at, reason, settlement);
    }

    /**
     * The money side of the records that ended the booking — what was kept, what came back, and the share of
     * the ladder that decided it. Null when no record carries figures (a booking cancelled before they were
     * kept) or when several rides settled in different currencies, which are never added together — the same
     * rule {@link #wholeTransferCancellation} follows; each ride's refund still appears on its own in
     * {@link BookingView.PaymentSummaryView#refunds()}.
     */
    private BookingView.SettlementView settlement(List<Settled> closing) {
        List<Settled> figured = closing.stream().filter(Settled::carriesFigures).toList();
        if (figured.isEmpty()) {
            return null;
        }
        Money fee = sum(figured, Settled::kept);
        Money refunded = sum(figured, Settled::refunded);
        if (fee == null && refunded == null) {
            return null;
        }
        Money basis = fee == null ? refunded
                : refunded == null ? fee
                : fee.currency() == refunded.currency() ? fee.add(refunded) : null;
        // One share only when one share decided everything: null when no tier did (special terms, or no tier
        // still open) or when the rides settled under different tiers. The percent is a label, the money is the truth.
        List<Integer> percents = figured.stream().map(this::refundPercent).toList();
        Integer percent = percents.contains(null) || percents.stream().distinct().count() != 1
                ? null : percents.getFirst();
        BookingView.RefundVehicle vehicle = refunded != null && refunded.isPositive()
                ? BookingView.RefundVehicle.STORE_CREDIT : null;
        return new BookingView.SettlementView(money(basis), money(fee), money(refunded), percent, vehicle);
    }

    /** One side of several settlements added up — only when it is all one currency; else null. */
    private static Money sum(List<Settled> settled, Function<Settled, Money> side) {
        List<Money> figures = settled.stream().map(side).filter(Objects::nonNull).toList();
        if (figures.isEmpty() || figures.stream().map(Money::currency).distinct().count() != 1) {
            return null;
        }
        return figures.stream().reduce(Money::add).orElse(null);
    }

    /** The tier share the record followed, looked up in its frozen policy — null when none did or it is not there. */
    private Integer refundPercent(Settled settled) {
        UUID tierId = settled.record().tierId();
        if (tierId == null || settled.policy() == null) {
            return null;
        }
        return settled.policy().tiers().stream()
                .filter(tier -> tierId.equals(tier.id()))
                .map(CancellationPolicy.Tier::refundPercent)
                .findFirst()
                .orElse(null);
    }

    /**
     * A frozen settlement record beside the frozen policy that decided its tier — the pair a percent is looked
     * up from. Its two money sides are the customer's: what was kept and what came back, both nullable on a
     * record written without figures.
     */
    private record Settled(Cancellation record, CancellationPolicy policy) {

        Money kept() {
            return record.chargedSales() == null ? null : record.chargedSales().money();
        }

        Money refunded() {
            return record.refundSales() == null ? null : record.refundSales().money();
        }

        boolean carriesFigures() {
            return kept() != null || refunded() != null;
        }
    }

    private static final Comparator<Settled> OLDEST_FIRST = Comparator.comparing(
            (Settled settled) -> settled.record().cancelledAt(), Comparator.nullsLast(Comparator.naturalOrder()));

    /**
     * Every settlement record on the booking, oldest first — the source of what came back. An excursion may
     * carry two: a pickup dropped on its own earlier, and the trip; a transfer carries one per cancelled ride.
     * A pickup cancelled WITH its trip has a record without figures (the trip's settlement covers it) and so
     * contributes nothing here — the money is never counted twice.
     */
    private List<Settled> settlements(Booking booking) {
        List<Settled> all = new ArrayList<>();
        if (booking instanceof ExcursionBooking excursion && excursion.trip() != null) {
            Trip trip = excursion.trip();
            if (trip.pickup() != null && trip.pickup().cancellation() != null) {
                all.add(new Settled(trip.pickup().cancellation(), trip.cancellationPolicy()));
            }
            all.addAll(closing(trip));
        } else if (booking instanceof TransferBooking transfer) {
            all.addAll(closing(transfer.rides()));
        }
        return all.stream().sorted(OLDEST_FIRST).toList();
    }

    /** The record whose settlement ends an excursion booking — the trip's; a pickup's alone never does. */
    private List<Settled> closing(Trip trip) {
        return trip.cancellation() == null ? List.of()
                : List.of(new Settled(trip.cancellation(), trip.cancellationPolicy()));
    }

    /**
     * The records that carry a cancelled transfer's money — one per cancelled ride, oldest first. A ride called
     * off earlier is part of what the customer lost, so it counts alongside the one that ended the booking.
     */
    private List<Settled> closing(List<Ride> rides) {
        return rides.stream()
                .filter(ride -> ride.cancellation() != null)
                .map(ride -> new Settled(ride.cancellation(), ride.cancellationPolicy()))
                .sorted(OLDEST_FIRST)
                .toList();
    }

    /**
     * Everything refunded on this booking, added up — null when nothing was. Refunds are read from the
     * settlement records rather than by lowering the charge, so the card can show what was paid AND what came
     * back; a partial refund is not expressible as a single figure.
     */
    private BookingView.MoneyView refunded(BookingView.PaymentSummaryView payment) {
        List<BookingView.RefundView> refunds = payment.refunds();
        if (refunds.isEmpty()) {
            return null;
        }
        BigDecimal total = refunds.stream()
                .map(BookingView.RefundView::amount)
                .filter(Objects::nonNull)
                .map(BookingView.MoneyView::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String currency = refunds.stream()
                .map(BookingView.RefundView::amount)
                .filter(Objects::nonNull)
                .map(BookingView.MoneyView::currency)
                .findFirst()
                .orElse(null);
        return total.signum() == 0 || currency == null ? null : new BookingView.MoneyView(total, currency);
    }

    /**
     * What was paid, and every refund with where it stands. The charge is the payment row that took the money.
     * The refunds are what the frozen settlement records returned — no payment row is written when a
     * cancellation grants store credit, so reading rows found nothing and told every cancelled customer
     * "no refund" — each granted in the same commit chain as the cancellation and spendable at once, so it
     * reads as delivered rather than "on its way". A processor refund row, should one ever be written, is money
     * back on the card: settled when the movement is, in progress while it is only owed.
     */
    private BookingView.PaymentSummaryView paymentSummary(Booking booking) {
        List<Payment> payments = booking.payments();
        BookingView.MoneyView paid = payments.stream()
                .filter(payment -> payment.kind() == Payment.Kind.CHARGE)
                .map(Payment::money)
                .filter(Objects::nonNull)
                .findFirst()
                .map(this::money)
                .orElse(null);
        List<BookingView.RefundView> refunds = new ArrayList<>();
        for (Settled settled : settlements(booking)) {
            Money back = settled.refunded();
            if (back != null && back.isPositive()) {
                refunds.add(new BookingView.RefundView(money(back),
                        BookingView.RefundStatus.PAID, BookingView.RefundVehicle.STORE_CREDIT));
            }
        }
        payments.stream()
                .filter(payment -> payment.kind() == Payment.Kind.REFUND)
                .forEach(payment -> refunds.add(new BookingView.RefundView(money(payment.money()),
                        payment.status() == PaymentState.Status.PENDING
                                ? BookingView.RefundStatus.IN_PROGRESS : BookingView.RefundStatus.PAID,
                        BookingView.RefundVehicle.CARD)));
        return new BookingView.PaymentSummaryView(paid, List.copyOf(refunds));
    }

    /**
     * The decided cancellation block for one service: the ladder resolved against its own departure, the free
     * window, and — when allowed — the refund a cancellation right now would produce, computed with the same
     * tier math the real cancellation uses.
     */
    private BookingView.CancellationOptionView cancellationOption(boolean allowed, CancellationPolicy policy,
            LocalDateTime now, Sales sales) {
        // The deadlines are already moments — frozen at sale — so the ladder is read off, not recomputed
        // against a departure that may since have moved. Most generous first is the order a customer reads.
        List<BookingView.RefundTierView> terms = policy == null ? List.of()
                : policy.tiers().stream()
                        .filter(tier -> tier.until() != null)
                        .sorted(Comparator.comparingInt(CancellationPolicy.Tier::refundPercent).reversed())
                        .map(tier -> new BookingView.RefundTierView(tier.refundPercent(), tier.until()))
                        .toList();
        LocalDateTime freeUntil = policy == null ? null
                : policy.tiers().stream()
                        .filter(tier -> tier.refundPercent() == 100 && tier.until() != null)
                        .map(CancellationPolicy.Tier::until)
                        .max(Comparator.naturalOrder())
                        .orElse(null);
        BookingView.RefundPreviewView preview = null;
        if (allowed && sales != null) {
            int percent = Optional.ofNullable(policy)
                    .flatMap(p -> p.tierFor(now))
                    .map(CancellationPolicy.Tier::refundPercent)
                    .orElse(0);
            preview = new BookingView.RefundPreviewView(moneyOf(sales.refundShare(percent)), percent);
        }
        return new BookingView.CancellationOptionView(allowed, freeUntil, preview, terms);
    }

    /**
     * Whether the answers may still change, and until when. {@code allowed} leans on the same
     * {@link BookingFields.AmendmentRule#allowsChangeAt} the write path enforces; {@code until} is the same
     * arithmetic spelled out, kept even when the window has closed so the page can say when it did.
     */
    private BookingView.AmendmentView amendment(BookingFields fields, boolean serviceHeld,
            LocalDateTime serviceMoment, LocalDateTime now) {
        BookingFields.AmendmentRule rule = fields == null ? null : fields.rule();
        if (rule == null || rule.policy() != BookingFields.AmendmentRule.Policy.ALLOWED) {
            return new BookingView.AmendmentView(false, null);
        }
        LocalDateTime until = serviceMoment == null ? null
                : rule.hoursBeforeStart() == null ? serviceMoment
                        : serviceMoment.minusHours(rule.hoursBeforeStart());
        boolean allowed = serviceHeld && rule.allowsChangeAt(now, serviceMoment);
        return new BookingView.AmendmentView(allowed, until);
    }

    /**
     * The frozen question set, passed through whole — every question, answered or not, because
     * {@code PUT /details} is wholesale and a client cannot build a valid body from answers alone.
     *
     * <p>The traveller grouping is left to the client: {@link BookingView.AnswerScope} plus the party size on
     * the booking say everything needed, so there is nothing to pre-compute here.
     */
    /**
     * A ride's details block: the shared questions without the leg-logistics codes, under the ride's own
     * amendment window. {@code transfer.leg*.*} answers are the raw material the typed flight, room and
     * collection time were lifted from — they stay off the customer surface so the fact lives once.
     */
    private BookingView.TravellerDetailsView rideDetails(BookingFields fields, Party party,
            BookingView.AmendmentView amendment) {
        if (fields == null && party == null) {
            return null;
        }
        List<BookingView.FieldView> visible = fields == null ? List.of()
                : fields.fields().stream()
                        .filter(field -> field.code() == null || !field.code().startsWith("transfer.leg"))
                        .map(this::fieldView)
                        .toList();
        return new BookingView.TravellerDetailsView(visible, amendment);
    }

    /**
     * A ride's answers sit behind the fixed change window the write path enforces
     * ({@code Ride.CHANGE_WINDOW_HOURS} before the drive) — not behind a frozen amendment rule, which a
     * transfer never carries. Same shape as {@link #amendment}, different clock.
     */
    private BookingView.AmendmentView rideAmendment(boolean serviceHeld, LocalDateTime serviceMoment,
            LocalDateTime now) {
        LocalDateTime until = serviceMoment == null ? null
                : serviceMoment.minusHours(Ride.CHANGE_WINDOW_HOURS);
        boolean allowed = serviceHeld && until != null && now.isBefore(until);
        return new BookingView.AmendmentView(allowed, until);
    }

    private BookingView.TravellerDetailsView travellerDetails(BookingFields fields, Party party,
            BookingView.AmendmentView amendment) {
        // `party` decides nothing about the content — it is only the nullity signal: a service with neither
        // questions nor travellers has no details block at all, whereas a service with travellers but no
        // questions still has an answer to "can these be changed" (no), and the client must be able to say so
        // rather than render nothing.
        if (fields == null && party == null) {
            return null;
        }
        List<BookingView.FieldView> all = fields == null ? List.of()
                : fields.fields().stream().map(this::fieldView).toList();
        return new BookingView.TravellerDetailsView(all, amendment);
    }

    private BookingView.FieldView fieldView(BookingFields.Field field) {
        List<BookingView.AnswerView> answers = field.answers().stream()
                .map(answer -> new BookingView.AnswerView(answer.participantIndex(), answer.value()))
                .toList();
        return new BookingView.FieldView(field.code(), field.label(),
                field.type() == null ? null : BookingView.AnswerType.valueOf(field.type().name()),
                field.options(), field.required(),
                field.scope() == null ? null : BookingView.AnswerScope.valueOf(field.scope().name()),
                answers);
    }

    private BookingView.PartyView party(Party party) {
        return party == null ? null : new BookingView.PartyView(party.adults(), party.childAges());
    }

    private BookingView.PlaceView place(Place place) {
        return place == null ? null
                : new BookingView.PlaceView(place.name(),
                        place.type() == null ? null : BookingView.PlaceKind.valueOf(place.type().name()));
    }

    private BookingView.VehicleView vehicle(Vehicle vehicle) {
        if (vehicle == null) {
            return null;
        }
        Vehicle.Features features = vehicle.features();
        return new BookingView.VehicleView(vehicle.category(), vehicle.make(), vehicle.model(),
                vehicle.maxPax(), vehicle.imageId(),
                features == null ? null : new BookingView.FeaturesView(features.airConditioning(),
                        features.wifi(), features.childSeat(), features.wheelchairAccessible()));
    }

    /** Only the shape's own half is filled — the compiler walks this switch through both cases. */
    private BookingView.FlightView flight(FlightDetails flight) {
        return switch (flight) {
            case null -> null;
            case FlightDetails.Arrival arrival -> new BookingView.FlightView(BookingView.FlightKind.ARRIVAL,
                    arrival.flightNumber(), arrival.departureAirport(), arrival.arrivalTime(), null, null);
            case FlightDetails.Departure departure -> new BookingView.FlightView(
                    BookingView.FlightKind.DEPARTURE, departure.flightNumber(), null, null,
                    departure.destinationAirport(), departure.takeoffTime());
        };
    }

    private boolean isAhead(LocalDateTime moment, LocalDateTime now) {
        return moment != null && now.isBefore(moment);
    }

    private BookingView.MoneyView moneyOf(Sales sales) {
        return sales == null ? null : money(sales.money());
    }

    private BookingView.MoneyView money(Money money) {
        return money == null ? null : new BookingView.MoneyView(money.amount(), money.currency().name());
    }
}
