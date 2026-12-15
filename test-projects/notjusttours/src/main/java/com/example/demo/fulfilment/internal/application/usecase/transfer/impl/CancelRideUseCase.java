package com.example.demo.fulfilment.internal.application.usecase.transfer.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.transfer.CancelRide;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link CancelRide} — the operator's surface: load, kind-check, hand the leg to
 * {@code TransferBooking.cancelRide}, save. The domain owns the guards (closed/blocked, driven-day,
 * no-longer-held) and the frozen-ladder settlement; no moment gate here — the office may record a same-day
 * cancellation after the drive began, because reconciling the day is their job.
 */
@UseCase("fulfilmentCancelRide")
class CancelRideUseCase implements CancelRide {

    private final BookingRepository bookings;
    private final Clock clock;

    CancelRideUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void cancel(String bookingReference, UUID rideId, UUID operatorId, CancellationReason reason,
            String note) {
        Booking booking = bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        if (!(booking instanceof TransferBooking transfer)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.TRANSFER, booking.kind());
        }
        // Judged in the ride's own zone — the drive's release cutoff is counted back from its local pickup time.
        java.time.ZoneId zone = transfer.rides().stream()
                .filter(ride -> rideId != null && rideId.equals(ride.id()))
                .findFirst()
                .map(com.example.demo.fulfilment.internal.domain.transfer.Ride::zone)
                .orElse(null);
        transfer.cancelRide(rideId, BusinessTime.now(clock, zone), new CancellationRequest(clock.instant(),
                operatorId, ActorRole.ADMIN, reason,
                note == null || note.isBlank() ? null : note.trim(), null));
        bookings.save(transfer);
    }
}
