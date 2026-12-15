package com.example.demo.fulfilment.internal.application.usecase.booking.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.booking.CancelBooking;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link CancelBooking}: load, hand the act to whichever kind the aggregate is, and
 * save. The domain owns everything — the closed/blocked refusal, the already-cancelled quiet return, the
 * day-based departure guards, the frozen-ladder settlement, and the per-service {@code CustomerOwedMoney}
 * (one per ride on a transfer, in that ride's own currency). The save is what publishes them: the refund and
 * the cancellation commit together or not at all.
 */
@UseCase("fulfilmentCancelBooking")
class CancelBookingUseCase implements CancelBooking {

    private final BookingRepository bookings;
    private final Clock clock;

    CancelBookingUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void cancel(String bookingReference, UUID operatorId, CancellationReason reason, String note) {
        Booking booking = bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        booking.cancel(BusinessTime.now(clock), new CancellationRequest(clock.instant(), operatorId,
                ActorRole.ADMIN, reason, blankToNull(note), null));
        bookings.save(booking);
    }

    /** A note is the operator's words or nothing — whitespace is nothing. */
    private static String blankToNull(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }
}
