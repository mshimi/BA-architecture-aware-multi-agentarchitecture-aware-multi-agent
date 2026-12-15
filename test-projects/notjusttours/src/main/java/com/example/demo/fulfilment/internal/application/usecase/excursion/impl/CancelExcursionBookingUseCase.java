package com.example.demo.fulfilment.internal.application.usecase.excursion.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.TripException;
import com.example.demo.fulfilment.internal.application.usecase.excursion.CancelExcursionBooking;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link CancelExcursionBooking}: load owner-scoped, ask the customer's one extra
 * question (has it departed?), then hand the act to the aggregate and save.
 *
 * <p>The domain owns everything money- and state-shaped — the frozen-tier arithmetic, the already-cancelled
 * quiet return, the held-by-the-customer and day-has-passed guards, the closed/blocked work refusal. What
 * this class adds is only what the domain deliberately does not know: who is asking (the owner scope and the
 * {@code CUSTOMER} role), the clock, and the transaction.
 *
 * <p><strong>The save is not optional.</strong> {@code ExcursionBooking.cancel} queues the
 * {@code TripCancelled} and {@code CustomerOwedMoney} events on the aggregate, and it is
 * {@code BookingRepository.save} that publishes them — that is what turns the refund into store credit, in
 * the same transaction as the cancellation itself. A cancel left to a dirty-check flush refunds nobody.
 */
@UseCase("fulfilmentCancelExcursionBooking")
class CancelExcursionBookingUseCase implements CancelExcursionBooking {

    private final BookingRepository bookings;
    private final Clock clock;

    CancelExcursionBookingUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void cancel(String bookingReference, UUID customerId, String note) {
        ExcursionBooking excursion = loadOwnedExcursion(bookingReference, customerId);
        LocalDateTime now = requireBeforeDeparture(bookingReference, excursion);
        excursion.cancel(now, new CancellationRequest(clock.instant(), customerId, ActorRole.CUSTOMER,
                CancellationReason.CUSTOMER_REQUEST, blankToNull(note), null));
        bookings.save(excursion);
    }

    @Override
    @Transactional
    public boolean cancelPickup(String bookingReference, UUID customerId) {
        ExcursionBooking excursion = loadOwnedExcursion(bookingReference, customerId);
        LocalDateTime now = requireBeforeDeparture(bookingReference, excursion);
        boolean cancelled = excursion.cancelPickup(now, new CancellationRequest(clock.instant(), customerId,
                ActorRole.CUSTOMER, CancellationReason.CUSTOMER_REQUEST, null, null)).isPresent();
        bookings.save(excursion);
        return cancelled;
    }

    /** Owner-scoped and kind-checked: a foreign or missing reference answers alike, a transfer answers 409. */
    private ExcursionBooking loadOwnedExcursion(String bookingReference, UUID customerId) {
        Booking booking = bookings.findByReference(bookingReference)
                .filter(found -> found.isOwnedBy(customerId))
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        if (!(booking instanceof ExcursionBooking excursion)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.EXCURSION, booking.kind());
        }
        if (excursion.trip() == null) {
            throw new BookingException.BookingNotFound(bookingReference, "it holds no trip");
        }
        return excursion;
    }

    /**
     * The customer's own gate, on top of the domain's day-based one: their view stops offering the action at
     * the departure moment, and the write path must refuse what the view stopped offering — a trip that has
     * left is a delivery outcome for ops, not an agreement the traveller can undo.
     */
    private LocalDateTime requireBeforeDeparture(String bookingReference, ExcursionBooking excursion) {
        Trip trip = excursion.trip();
        // "Now" in the TRIP's zone, not the business's: departureAt is wall time where the trip departs, so
        // comparing it against Cairo's clock would move every cutoff by the offset between the two.
        LocalDateTime now = BusinessTime.now(clock, trip.schedule() == null ? null : trip.schedule().zone());
        LocalDateTime departureAt = trip.schedule() == null ? null : trip.schedule().departureAt();
        if (departureAt != null && !now.isBefore(departureAt)) {
            throw new TripException.DepartureHasPassed(trip.id(), departureAt);
        }
        return now;
    }

    /** A note is the customer's words or nothing — whitespace is nothing. */
    private static String blankToNull(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }
}
