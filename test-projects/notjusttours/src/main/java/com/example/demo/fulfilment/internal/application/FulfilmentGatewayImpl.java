package com.example.demo.fulfilment.internal.application;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.FulfilmentGateway;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public {@link FulfilmentGateway}, backed by the same load-ask-save shape as the status use case: the
 * domain decides ({@code Booking.blockForPayment} refuses anything not CLOSED, {@code Trip.recordReview}
 * takes only the first stamp), this class supplies the moment and the transaction. The review stamp is the
 * one lenient path — an unknown or non-excursion reference no-ops rather than throws, because the review
 * row is the truth and a mismatch here must never fail the customer's submit.
 */
@Component
class FulfilmentGatewayImpl implements FulfilmentGateway {

    private final BookingRepository bookings;
    private final Clock clock;

    FulfilmentGatewayImpl(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void blockForPayment(String bookingReference, UUID operatorId) {
        Booking booking = bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        booking.blockForPayment(clock.instant(), operatorId);
        bookings.save(booking);
    }

    @Override
    @Transactional
    public void recordExcursionReviewed(String bookingReference, int overallRating) {
        bookings.findByReference(bookingReference)
                .filter(ExcursionBooking.class::isInstance)
                .map(booking -> (ExcursionBooking) booking)
                .filter(booking -> booking.trip() != null)
                .ifPresent(booking -> {
                    booking.trip().recordReview(overallRating, clock.instant());
                    bookings.save(booking);
                });
    }
}
