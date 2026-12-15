package com.example.demo.fulfilment.internal.application.usecase.excursion.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.excursion.CancelExcursionPickup;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link CancelExcursionPickup}: load, kind-check, hand the act to the aggregate,
 * save. The domain owns the guards (closed/blocked work refusal, {@code REQUIRED}-pickup refusal, the held
 * and departed gates) and the money (the trip's tier, the totals shedding the pickup's share); the save is
 * what publishes the {@code CustomerOwedMoney} the aggregate may have queued — no save, no refund.
 */
@UseCase("fulfilmentCancelExcursionPickup")
class CancelExcursionPickupUseCase implements CancelExcursionPickup {

    private final BookingRepository bookings;
    private final Clock clock;

    CancelExcursionPickupUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public boolean cancel(String bookingReference, UUID operatorId, CancellationReason reason, String note) {
        Booking booking = bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        if (!(booking instanceof ExcursionBooking excursion)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.EXCURSION, booking.kind());
        }
        // The pickup's own deadline is measured against the trip it belongs to, in that trip's zone.
        boolean cancelled = excursion.cancelPickup(BusinessTime.now(clock, tripZone(excursion)),
                new CancellationRequest(clock.instant(), operatorId, ActorRole.ADMIN, reason, note, null))
                .isPresent();
        bookings.save(booking);
        return cancelled;
    }

    /** The trip's frozen zone, or {@code null} for the business's own when the trip has no resolved schedule. */
    private static java.time.ZoneId tripZone(ExcursionBooking excursion) {
        return excursion.trip() == null || excursion.trip().schedule() == null
                ? null : excursion.trip().schedule().zone();
    }
}
