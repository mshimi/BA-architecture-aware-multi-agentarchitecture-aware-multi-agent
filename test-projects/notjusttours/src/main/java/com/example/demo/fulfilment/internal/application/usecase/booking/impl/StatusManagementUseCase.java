package com.example.demo.fulfilment.internal.application.usecase.booking.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.booking.StatusManagement;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.shared.annotations.UseCase;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moving a booking's WORK state — open, closed, blocked. Says nothing about the agreement: a cancelled booking
 * is still worked on, and closing one is how that work ends.
 *
 * <p>Each method is load, ask, save. The domain decides whether the move is allowed — this class does not
 * repeat the rule, it just refuses to be the place a rule lives. What it does own is the two things the domain
 * cannot supply: the moment (from the injected {@link Clock}, never {@code Instant.now()} inside an entity)
 * and the transaction.
 *
 * <p><strong>The save is not optional.</strong> It is what makes the change durable AND what publishes any
 * events the aggregate registered — Spring Data's repository proxy drains the queue on {@code save}, and a
 * booking left to a dirty-check flush publishes nothing at all, silently.
 */
@UseCase("fulfilmentBookingStatusManagement")
class StatusManagementUseCase implements StatusManagement {

    private final BookingRepository bookings;
    private final Clock clock;

    StatusManagementUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void open(String bookingReference, UUID operatorId) {
        Booking booking = find(bookingReference);
        booking.open(clock.instant(), operatorId);
        bookings.save(booking);
    }

    @Override
    @Transactional
    public void close(String bookingReference, UUID operatorId) {
        Booking booking = find(bookingReference);
        booking.close(clock.instant(), operatorId);
        bookings.save(booking);
    }

    @Override
    @Transactional
    public void block(String bookingReference, UUID operatorId) {
        Booking booking = find(bookingReference);
        booking.block(clock.instant(), operatorId);
        bookings.save(booking);
    }

    private Booking find(String bookingReference) {
        return bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
    }
}
