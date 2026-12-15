package com.example.demo.fulfilment.internal.application.usecase.transfer.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.transfer.ChangeBookingForm;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.transfer.RideOperation;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link ChangeBookingForm}: load, kind-check, hand the whole form to the ride
 * through the booking, save. All-or-nothing is the aggregate's promise — a bad line refuses the lot; this
 * class adds only the clock, the actor and the transaction.
 */
@UseCase("fulfilmentChangeBookingForm")
class ChangeBookingFormUseCase implements ChangeBookingForm {

    private final BookingRepository bookings;
    private final Clock clock;

    ChangeBookingFormUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void change(String bookingReference, UUID rideId,
            List<RideOperation.ChangeBookingForm.Answer> answers, UUID actorId, ActorRole role) {
        apply(loadTransfer(bookingReference, null), rideId, answers, actorId, role);
    }

    @Override
    @Transactional
    public void changeAsCustomer(String bookingReference, UUID rideId,
            List<RideOperation.ChangeBookingForm.Answer> answers, UUID customerId) {
        apply(loadTransfer(bookingReference, customerId), rideId, answers, customerId, ActorRole.CUSTOMER);
    }

    private void apply(TransferBooking transfer, UUID rideId,
            List<RideOperation.ChangeBookingForm.Answer> answers, UUID actorId, ActorRole role) {
        transfer.operate(rideId, new RideOperation.ChangeBookingForm(answers, BusinessTime.now(clock),
                clock.instant(), actorId, role));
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
