package com.example.demo.cart.internal.shared;

import java.security.SecureRandom;

/**
 * Human-readable order reference generator ({@code ORD-} + 6 chars) — the checkout half of the old shared
 * order/booking series (the booking module keeps its own {@code BKG-} generator). Uses a 32-symbol alphabet
 * without the look-alikes {@code I O 0 1} so a reference is safe to read over the phone. Uniqueness is backstopped
 * by the unique DB column (a collision retry lives in the use case); 32<sup>6</sup> ≈ 10<sup>9</sup> keeps
 * collisions negligible.
 */
public final class References {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int BODY_LENGTH = 6;
    private static final SecureRandom RANDOM = new SecureRandom();

    private References() {
    }

    /** A fresh order reference, e.g. {@code ORD-7K3M9Q}. */
    public static String order() {
        return "ORD-" + body();
    }

    private static String body() {
        StringBuilder sb = new StringBuilder(BODY_LENGTH);
        for (int i = 0; i < BODY_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
