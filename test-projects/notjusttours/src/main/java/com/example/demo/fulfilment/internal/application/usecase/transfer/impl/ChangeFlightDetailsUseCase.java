package com.example.demo.fulfilment.internal.application.usecase.transfer.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.transfer.ChangeFlightDetails;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.transfer.RideOperation;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link ChangeFlightDetails}: load, kind-check, hand the command to the ride
 * through the booking, save. The domain owns the guards — the closed/blocked refusal, the no-flight
 * refusal, and the 12-hour window with its {@code ADMIN} exemption; this class adds only the clock, the
 * actor and the transaction.
 */
@UseCase("fulfilmentChangeFlightDetails")
class ChangeFlightDetailsUseCase implements ChangeFlightDetails {

    private final BookingRepository bookings;
    private final Clock clock;

    ChangeFlightDetailsUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void change(String bookingReference, UUID rideId, String flightNumber, String airport,
            LocalDateTime flightMoment, UUID actorId, ActorRole role) {
        apply(loadTransfer(bookingReference, null), rideId, flightNumber, airport, flightMoment, actorId, role);
    }

    @Override
    @Transactional
    public void changeAsCustomer(String bookingReference, UUID rideId, String flightNumber, String airport,
            LocalDateTime flightMoment, UUID customerId) {
        apply(loadTransfer(bookingReference, customerId), rideId, flightNumber, airport, flightMoment,
                customerId, ActorRole.CUSTOMER);
    }

    private void apply(TransferBooking transfer, UUID rideId, String flightNumber, String airport,
            LocalDateTime flightMoment, UUID actorId, ActorRole role) {
        transfer.operate(rideId, new RideOperation.ChangeFlight(flightNumber, airport, flightMoment,
                BusinessTime.now(clock), clock.instant(), actorId, role));
        bookings.save(transfer);
    }

    /** Owner-scoped when {@code ownerId} is given: a foreign reference answers exactly like a missing one. */
    private TransferBooking loadTransfer(String bookingReference, UUID ownerId) {
        Booking booking = bookings.findByReference(bookingReference)
                .filter(found -> ownerId == null || found.isOwnedBy(ownerId))
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        if (!(booking instanceof TransferBooking transfer)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.TRANSFER, booking.kind());
        }
        return transfer;
    }
}
