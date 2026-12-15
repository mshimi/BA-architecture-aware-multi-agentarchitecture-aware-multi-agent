package com.example.demo.fulfilment.internal.application.usecase.transfer.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.RideException;
import com.example.demo.fulfilment.internal.application.usecase.transfer.CancelTransferBooking;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link CancelTransferBooking}: load owner-scoped, ask the customer's one extra
 * question per ride (has its moment passed?), then hand the act to the aggregate and save. The domain owns
 * the money and the state — the frozen-ladder settlement per ride, the already-cancelled quiet returns, the
 * closed/blocked refusal, the day-based guards; what this class adds is the owner scope, the moment gate,
 * the clock and the transaction.
 *
 * <p><strong>The save is not optional</strong> — the aggregate queues one {@code RideCancelled} and one
 * {@code CustomerOwedMoney} per settled ride, and {@code BookingRepository.save} is what publishes them in
 * the same transaction as the cancellation: no credit is ever granted for a cancel that failed to store.
 */
@UseCase("fulfilmentCancelTransferBooking")
class CancelTransferBookingUseCase implements CancelTransferBooking {

    private final BookingRepository bookings;
    private final Clock clock;

    CancelTransferBookingUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void cancel(String bookingReference, UUID customerId, String note) {
        TransferBooking transfer = loadOwnedTransfer(bookingReference, customerId);
        // The customer's gate, ride by ride: their view stops offering the whole-booking action once any
        // standing leg has begun — what happened to it is a delivery outcome for ops, not theirs to undo.
        //
        // Each leg is judged in ITS OWN zone: a round trip's two drives are normally in the same city, but
        // nothing guarantees it, and the leg that has already left is the one that must refuse.
        for (Ride ride : standing(transfer)) {
            requireBeforeMoment(ride, BusinessTime.now(clock, ride.zone()));
        }
        // The booking-level cancellation is measured in the first standing leg's zone — the drive whose deadline
        // comes first is the one that governs cancelling the whole thing.
        transfer.cancel(BusinessTime.now(clock, firstStandingZone(transfer)), request(customerId, note));
        bookings.save(transfer);
    }

    @Override
    @Transactional
    public boolean cancelRide(String bookingReference, UUID rideId, UUID customerId, String note) {
        TransferBooking transfer = loadOwnedTransfer(bookingReference, customerId);
        // One leg, so one zone: the ride's own.
        LocalDateTime now = BusinessTime.now(clock, rideZone(transfer, rideId));
        transfer.rides().stream()
                .filter(ride -> rideId != null && rideId.equals(ride.id()))
                .filter(ride -> ride.inCustomerState(CustomerState.Status.CONFIRMED))
                .forEach(ride -> requireBeforeMoment(ride, now));
        boolean cancelled = transfer.cancelRide(rideId, now, request(customerId, note));
        bookings.save(transfer);
        return cancelled;
    }

    /** Owner-scoped and kind-checked: a foreign or missing reference answers alike, an excursion answers 409. */
    private TransferBooking loadOwnedTransfer(String bookingReference, UUID customerId) {
        Booking booking = bookings.findByReference(bookingReference)
                .filter(found -> found.isOwnedBy(customerId))
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        if (!(booking instanceof TransferBooking transfer)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.TRANSFER, booking.kind());
        }
        return transfer;
    }

    private List<Ride> standing(TransferBooking transfer) {
        return transfer.rides().stream()
                .filter(ride -> ride.inCustomerState(CustomerState.Status.CONFIRMED))
                .toList();
    }

    /** A ride whose moment has passed is no longer the traveller's to undo — by the MOMENT, like their view. */
    /** The zone of the first standing leg — {@code null} (the business's own) when none is standing. */
    private java.time.ZoneId firstStandingZone(TransferBooking transfer) {
        return standing(transfer).stream().findFirst().map(Ride::zone).orElse(null);
    }

    /** One named ride's zone — {@code null} (the business's own) when it does not resolve. */
    private static java.time.ZoneId rideZone(TransferBooking transfer, UUID rideId) {
        return transfer.rides().stream()
                .filter(ride -> rideId != null && rideId.equals(ride.id()))
                .findFirst()
                .map(Ride::zone)
                .orElse(null);
    }

    private static void requireBeforeMoment(Ride ride, LocalDateTime now) {
        LocalDateTime moment = ride.serviceMoment();
        if (moment != null && !now.isBefore(moment)) {
            throw new RideException.RideAlreadyDriven(ride.id(), moment);
        }
    }

    private CancellationRequest request(UUID customerId, String note) {
        return new CancellationRequest(clock.instant(), customerId, ActorRole.CUSTOMER,
                CancellationReason.CUSTOMER_REQUEST,
                note == null || note.isBlank() ? null : note.trim(), null);
    }
}
