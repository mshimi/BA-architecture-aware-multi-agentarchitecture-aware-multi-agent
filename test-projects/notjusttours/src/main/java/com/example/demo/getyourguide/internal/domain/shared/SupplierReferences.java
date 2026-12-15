package com.example.demo.getyourguide.internal.domain.shared;

import java.security.SecureRandom;

/**
 * Short opaque supplier references for the GetYourGuide wire. The Supplier API caps
 * {@code bookingReference} at 25 characters; a UUID-based reference is 42. A prefix plus
 * twelve symbols from a 32-symbol alphabet gives 60 bits of entropy in 18 characters, and the
 * environment-scoped unique constraints turn the astronomically rare collision into a retry.
 */
public final class SupplierReferences {
    /** No 0/O/1/I so a reference can be read back over the phone without ambiguity. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private SupplierReferences() {
    }

    public static String reservation() { return mint("NJT-R-"); }

    public static String booking() { return mint("NJT-B-"); }

    public static String ticket() { return mint("NJT-T-"); }

    static String mint(String prefix) {
        var value = new StringBuilder(prefix.length() + LENGTH).append(prefix);
        for (int i = 0; i < LENGTH; i++) value.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return value.toString();
    }
}
