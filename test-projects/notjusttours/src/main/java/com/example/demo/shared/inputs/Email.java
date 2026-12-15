package com.example.demo.shared.inputs;

import java.util.regex.Pattern;

/**
 * A validated email address. Normalised on construction (trimmed + lowercased) and checked against a
 * pragmatic {@code local@domain.tld} shape, so an invalid address can never be passed around.
 */
public record Email(String value) {

    /** RFC 5321 caps an address at 254 characters. */
    public static final int MAX_LENGTH = 254;

    private static final Pattern PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public Email {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("email must not be blank");
        }
        value = value.trim().toLowerCase();
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("email must be at most " + MAX_LENGTH + " characters");
        }
        if (!PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("invalid email address: " + value);
        }
    }
}