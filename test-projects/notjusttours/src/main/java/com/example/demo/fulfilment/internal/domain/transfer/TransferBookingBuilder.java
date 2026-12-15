package com.example.demo.fulfilment.internal.domain.transfer;

import com.example.demo.fulfilment.internal.domain.agreement.BookingBuilder;

/**
 * Fills the shared {@link com.example.demo.fulfilment.internal.domain.booking.Booking} fields through the base
 * builder, and the rides here.
 */
public class TransferBookingBuilder extends BookingBuilder<TransferBookingBuilder> {

    private final TransferBooking booking;

    TransferBookingBuilder() {
        this(new TransferBooking());
    }

    private TransferBookingBuilder(TransferBooking booking) {
        super(booking);
        this.booking = booking;
    }

    public TransferBookingBuilder rides(Rides rides) {
        booking.rides = rides;
        return this;
    }

    @Override
    protected TransferBookingBuilder self() {
        return this;
    }

    public TransferBooking build() {
        return booking;
    }
}
