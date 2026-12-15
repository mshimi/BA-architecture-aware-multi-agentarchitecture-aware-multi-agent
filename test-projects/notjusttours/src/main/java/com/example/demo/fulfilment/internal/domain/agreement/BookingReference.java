package com.example.demo.fulfilment.internal.domain.agreement;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * The booking's human-readable reference — {@code BKG-} followed by six characters. Its own series, never derived
 * from the order; unique across every kind of booking. The one identifier that leaves the system: printed on a
 * voucher, quoted in an email, read aloud down a phone line.
 */
@Embeddable
public class BookingReference {

    /** The reference as it is shown and spoken, prefix included. */
    @Column(name = "reference", nullable = false, length = 32)
    private String value;

    /** The reference as it is shown and spoken — for the aggregate's own event minting. */
    String value() {
        return value;
    }

    public static BookingReference of(String value) {
        BookingReference reference = new BookingReference();
        reference.value = value;
        return reference;
    }
}
