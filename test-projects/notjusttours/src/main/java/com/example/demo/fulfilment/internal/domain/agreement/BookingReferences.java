package com.example.demo.fulfilment.internal.domain.agreement;

/**
 * The source of fresh booking references — a port, implemented by {@code infrastructure}. Each call mints the
 * next {@code BKG-} reference from the module's own series, unique across every kind of booking.
 */
public interface BookingReferences {

    /** A fresh reference, never handed out before. */
    BookingReference next();
}
