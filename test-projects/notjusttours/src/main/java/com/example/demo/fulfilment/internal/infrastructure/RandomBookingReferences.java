package com.example.demo.fulfilment.internal.infrastructure;

import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReferences;
import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/**
 * The {@code BookingReferences} port: {@code BKG-} plus six characters from an alphabet with the look-alikes
 * {@code I O 0 1} removed — the reference is read aloud down phone lines. Uniqueness is checked against the
 * table and retried; the unique index remains the last word under concurrency.
 */
@Component
class RandomBookingReferences implements BookingReferences {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 6;
    private static final int MAX_ATTEMPTS = 10;

    private final SecureRandom random = new SecureRandom();
    private final BookingRepositoryJPA jpa;

    RandomBookingReferences(BookingRepositoryJPA jpa) {
        this.jpa = jpa;
    }

    @Override
    public BookingReference next() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = "BKG-" + suffix();
            if (!jpa.existsByReferenceValue(candidate)) {
                return BookingReference.of(candidate);
            }
        }
        throw new IllegalStateException(
                "no unique booking reference in " + MAX_ATTEMPTS + " attempts — the series is running out");
    }

    private String suffix() {
        StringBuilder suffix = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            suffix.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return suffix.toString();
    }
}
