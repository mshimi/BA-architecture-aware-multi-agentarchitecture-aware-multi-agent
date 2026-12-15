package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.fulfilment.internal.domain.agreement.BookingBuilder;

/**
 * Fills the shared {@link com.example.demo.fulfilment.internal.domain.booking.Booking} fields through the base
 * builder, and the trip here.
 */
public class ExcursionBookingBuilder extends BookingBuilder<ExcursionBookingBuilder> {

    private final ExcursionBooking booking;

    ExcursionBookingBuilder() {
        this(new ExcursionBooking());
    }

    private ExcursionBookingBuilder(ExcursionBooking booking) {
        super(booking);
        this.booking = booking;
    }

    public ExcursionBookingBuilder trip(Trip trip) {
        booking.trip = trip;
        return this;
    }

    @Override
    protected ExcursionBookingBuilder self() {
        return this;
    }

    public ExcursionBooking build() {
        return booking;
    }
}
