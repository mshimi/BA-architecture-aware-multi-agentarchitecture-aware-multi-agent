package com.example.demo.fulfilment.internal.application.usecase.admin.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.admin.AdminCancellation;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationTerms;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.Pickup;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link AdminCancellation}: validate the decided money against the standing
 * figures, build the request, hand the act to the aggregate, save. The domain still owns every gate
 * (closed/blocked, already-cancelled, day-passed) and the settlement arithmetic — an override changes
 * the MONEY, never the gates — and the save is what publishes the refund events, so the settlement and
 * the {@code CustomerOwedMoney} commit together or not at all.
 *
 * <p>The validation this class adds is the part the domain cannot do: an exact figure must fit inside
 * what the customer actually stands at, in the currency they were charged in, and must aim at exactly
 * one service — all questions about the ask, answered before anything moves.
 */
@UseCase("fulfilmentAdminCancellation")
class AdminCancellationUseCase implements AdminCancellation {

    private final BookingRepository bookings;
    private final Clock clock;

    AdminCancellationUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void cancelBooking(String bookingReference, Command command) {
        Booking booking = load(bookingReference);
        if (needsExactFigures(bookingReference, command)) {
            StandingFigures figures = wholeBookingFigures(booking);
            validateExactFigures(bookingReference, command, figures.sales(), figures.cost());
        }
        booking.cancel(BusinessTime.now(clock, bookingZone(booking)), request(command));
        bookings.save(booking);
    }

    @Override
    @Transactional
    public boolean cancelRide(String bookingReference, UUID rideId, Command command) {
        Booking booking = load(bookingReference);
        if (!(booking instanceof TransferBooking transfer)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.TRANSFER, booking.kind());
        }
        if (needsExactFigures(bookingReference, command)) {
            Ride ride = transfer.rides().stream()
                    .filter(one -> one.id().equals(rideId))
                    .findFirst()
                    .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference,
                            "it holds no ride " + rideId));
            validateExactFigures(bookingReference, command, ride.sales(), ride.cost());
        }
        boolean cancelled = transfer.cancelRide(rideId, BusinessTime.now(clock, rideZone(transfer, rideId)),
                request(command));
        bookings.save(transfer);
        return cancelled;
    }

    /**
     * The zone a booking's deadlines are measured in — the trip's for an excursion, the first standing ride's for
     * a transfer, {@code null} (the business's own) when neither resolves.
     *
     * <p>Admin cancellations run the same deadline maths as the customer's, so they must read the same clock.
     * An operator in Cairo cancelling a Palma trip is asking about Palma's deadline, not their own.
     */
    private static java.time.ZoneId bookingZone(Booking booking) {
        if (booking instanceof ExcursionBooking excursion) {
            return excursion.trip() == null || excursion.trip().schedule() == null
                    ? null : excursion.trip().schedule().zone();
        }
        if (booking instanceof TransferBooking transfer) {
            return transfer.rides().stream().findFirst().map(Ride::zone).orElse(null);
        }
        return null;
    }

    /** One named ride's zone — {@code null} (the business's own) when it does not resolve. */
    private static java.time.ZoneId rideZone(TransferBooking transfer, UUID rideId) {
        return transfer.rides().stream()
                .filter(one -> rideId != null && rideId.equals(one.id()))
                .findFirst()
                .map(Ride::zone)
                .orElse(null);
    }

    @Override
    @Transactional
    public boolean cancelPickup(String bookingReference, Command command) {
        Booking booking = load(bookingReference);
        if (!(booking instanceof ExcursionBooking excursion)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.EXCURSION, booking.kind());
        }
        if (needsExactFigures(bookingReference, command)) {
            Pickup pickup = excursion.trip() == null ? null : excursion.trip().pickup();
            if (pickup == null || pickup.isCancelled()) {
                throw new BookingException.InvalidCancellationTerms(bookingReference,
                        "there is no standing pickup to settle an exact figure against");
            }
            validateExactFigures(bookingReference, command, pickup.sales(), pickup.cost());
        }
        boolean cancelled = excursion
                .cancelPickup(BusinessTime.now(clock, bookingZone(excursion)), request(command))
                .isPresent();
        bookings.save(excursion);
        return cancelled;
    }

    private Booking load(String bookingReference) {
        return bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
    }

    // ── the terms ────────────────────────────────────────────────────────────────────────────

    /**
     * The request the aggregate receives — {@code BY_POLICY} carries no terms at all, so the domain
     * settles by the frozen ladder exactly as it does for a customer.
     */
    private CancellationRequest request(Command command) {
        return new CancellationRequest(clock.instant(), command.adminId(), ActorRole.ADMIN,
                command.reason(), blankToNull(command.note()), blankToNull(command.supplierNote()),
                termsFor(command));
    }

    private CancellationTerms termsFor(Command command) {
        if (command.mode() == Mode.BY_POLICY) {
            // Policy means the policy decides. A supplier override or a borne-by flag alongside it would
            // be a half-overridden ladder — refused at validation, so by here there is nothing to carry.
            return null;
        }
        CancellationTerms.Refund refund = command.mode() == Mode.FREE_OF_CHARGE
                ? CancellationTerms.Refund.FULL
                : CancellationTerms.Refund.AMOUNT;
        CancellationTerms.SupplierCharge supplier = command.supplierCharge() == null
                ? CancellationTerms.SupplierCharge.RELEASED
                : command.supplierCharge();
        return new CancellationTerms(refund, command.customRefund(), supplier,
                command.supplierChargeAmount(), command.refundBorneBySupplier());
    }

    // ── validation ───────────────────────────────────────────────────────────────────────────

    /** Whether the command carries an exact figure that must be checked against a standing one. */
    private boolean needsExactFigures(String reference, Command command) {
        validateShape(reference, command);
        return command.mode() == Mode.CUSTOM
                || command.supplierCharge() == CancellationTerms.SupplierCharge.AMOUNT;
    }

    /** The ask's internal consistency — mode and figures agreeing with each other. */
    private void validateShape(String reference, Command command) {
        if (command.mode() == Mode.BY_POLICY) {
            if (command.supplierCharge() != null || command.refundBorneBySupplier()
                    || command.customRefund() != null || command.supplierChargeAmount() != null) {
                throw new BookingException.InvalidCancellationTerms(reference,
                        "BY_POLICY means the frozen ladder decides both sides — "
                                + "use FREE_OF_CHARGE or CUSTOM to decide the money");
            }
            return;
        }
        if (command.mode() == Mode.CUSTOM && command.customRefund() == null) {
            throw new BookingException.InvalidCancellationTerms(reference,
                    "CUSTOM names no figure — state the exact refund, or use FREE_OF_CHARGE / BY_POLICY");
        }
        if (command.mode() == Mode.FREE_OF_CHARGE && command.customRefund() != null) {
            throw new BookingException.InvalidCancellationTerms(reference,
                    "FREE_OF_CHARGE refunds everything — it takes no figure of its own");
        }
        boolean supplierAmountNamed = command.supplierChargeAmount() != null;
        boolean supplierAmountMode = command.supplierCharge() == CancellationTerms.SupplierCharge.AMOUNT;
        if (supplierAmountNamed != supplierAmountMode) {
            throw new BookingException.InvalidCancellationTerms(reference, supplierAmountMode
                    ? "the supplier charge says AMOUNT but names no figure"
                    : "a supplier figure was named without the AMOUNT charge mode");
        }
    }

    /** An exact figure must fit inside the standing one, in the currency it stands in. */
    private void validateExactFigures(String reference, Command command, Sales standingSales,
            Cost standingCost) {
        if (command.mode() == Mode.CUSTOM) {
            requireFits(reference, command.customRefund(),
                    standingSales == null ? null : standingSales.money(), "refund", "the customer stands at");
        }
        if (command.supplierCharge() == CancellationTerms.SupplierCharge.AMOUNT) {
            requireFits(reference, command.supplierChargeAmount(),
                    standingCost == null ? null : standingCost.money(), "supplier charge",
                    "the supplier stands at");
        }
    }

    private static void requireFits(String reference, Money decided, Money standing, String side,
            String against) {
        if (standing == null) {
            throw new BookingException.InvalidCancellationTerms(reference,
                    "there is no standing figure to settle a " + side + " against");
        }
        if (decided.isNegative()) {
            throw new BookingException.InvalidCancellationTerms(reference,
                    "a " + side + " cannot be negative");
        }
        if (decided.currency() != standing.currency()) {
            throw new BookingException.InvalidCancellationTerms(reference,
                    "the " + side + " is in " + decided.currency() + " but " + against + " "
                            + standing.currency() + " — there is no FX here");
        }
        if (decided.compareTo(standing) > 0) {
            throw new BookingException.InvalidCancellationTerms(reference,
                    "the " + side + " of " + decided.amount() + " " + decided.currency()
                            + " exceeds " + against + " " + standing.amount() + " " + standing.currency());
        }
    }

    // ── the standing figures a whole-booking exact figure is checked against ────────────────

    /**
     * One service's figures, or a refusal — an exact amount cannot settle several services at once,
     * each in its own currency, so a multi-ride booking must be cancelled ride by ride (or free of
     * charge, which resolves per service).
     */
    private StandingFigures wholeBookingFigures(Booking booking) {
        if (booking instanceof ExcursionBooking excursion) {
            return new StandingFigures(
                    excursion.trip() == null ? null : excursion.trip().totalSales(),
                    excursion.trip() == null ? null : excursion.trip().totalCost());
        }
        if (booking instanceof TransferBooking transfer) {
            List<Ride> standing = transfer.rides().stream().filter(Ride::isConfirmed).toList();
            if (standing.size() != 1) {
                throw new BookingException.InvalidCancellationTerms(booking.referenceValue(),
                        standing.isEmpty()
                                ? "no ride is still standing — there is nothing to settle a figure against"
                                : standing.size() + " rides are standing, each settling in its own currency"
                                        + " — cancel each ride with its own figure, or use FREE_OF_CHARGE");
            }
            return new StandingFigures(standing.get(0).sales(), standing.get(0).cost());
        }
        throw new BookingException.InvalidCancellationTerms(booking.referenceValue(),
                "this kind has no standing figures to settle against");
    }

    private record StandingFigures(Sales sales, Cost cost) {
    }

    /** A note is the operator's words or nothing — whitespace is nothing. */
    private static String blankToNull(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }
}
