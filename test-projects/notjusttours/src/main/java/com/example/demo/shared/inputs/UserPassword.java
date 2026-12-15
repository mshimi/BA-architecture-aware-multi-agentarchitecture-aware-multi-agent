package com.example.demo.shared.inputs;

/**
 * A raw (plaintext) user password, validated on construction so an invalid one can never be passed
 * around: at least {@value #MIN_LENGTH} characters and at least one uppercase letter.
 *
 * <p>This wraps the <strong>plaintext</strong> value — hash it (bcrypt) before storage and never log
 * it. {@link #toString()} is redacted to avoid accidental leaks.
 */
public record UserPassword(String value) {

    /** Minimum length (at least). */
    public static final int MIN_LENGTH = 8;

    public UserPassword {
        if (value == null) {
            throw new IllegalArgumentException("password must not be null");
        }
        if (value.length() < MIN_LENGTH) {
            throw new IllegalArgumentException("password must be at least " + MIN_LENGTH + " characters");
        }
        if (value.chars().noneMatch(Character::isUpperCase)) {
            throw new IllegalArgumentException("password must include at least one uppercase letter");
        }
    }

    @Override
    public String toString() {
        return "UserPassword[REDACTED]";
    }
}