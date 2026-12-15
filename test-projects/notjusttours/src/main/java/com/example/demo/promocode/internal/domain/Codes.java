package com.example.demo.promocode.internal.domain;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Code-value helpers: normalization, custom-code validation and random generation. Codes live on printed
 * sheets and travel documents, so generated values use a 32-symbol alphabet without the look-alikes
 * {@code I}, {@code O}, {@code 0}, {@code 1} — 8 characters give 32<sup>8</sup> ≈ 1.1 × 10<sup>12</sup>
 * combinations, making collisions (and guessing) negligible. Values are stored and compared in their
 * normalized (trimmed, uppercase) form, which is what makes code lookup case-insensitive.
 */
public final class Codes {

    /** The printable alphabet for generated codes — A–Z and 2–9 minus the I/O/0/1 look-alikes. */
    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    /** Length of a generated code. */
    static final int GENERATED_LENGTH = 8;

    /** What a (normalized) custom code must look like: 4–32 chars of A–Z, 0–9 and '-'. */
    private static final Pattern CUSTOM_FORMAT = Pattern.compile("^[A-Z0-9-]{4,32}$");

    private static final SecureRandom RANDOM = new SecureRandom();

    private Codes() {
    }

    /** The stored/compared form of a code value: trimmed and uppercased ({@code null} stays null). */
    public static String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Normalize an admin-supplied custom code and validate its format.
     *
     * @throws PromoCodeException.InvalidCode when blank or not matching {@code ^[A-Z0-9-]{4,32}$}
     */
    public static String requireCustom(String code) {
        String normalized = normalize(code);
        if (normalized == null || !CUSTOM_FORMAT.matcher(normalized).matches()) {
            throw new PromoCodeException.InvalidCode(code);
        }
        return normalized;
    }

    /** A fresh random 8-character code from the printable alphabet (already normalized by construction). */
    public static String generate() {
        StringBuilder sb = new StringBuilder(GENERATED_LENGTH);
        for (int i = 0; i < GENERATED_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
