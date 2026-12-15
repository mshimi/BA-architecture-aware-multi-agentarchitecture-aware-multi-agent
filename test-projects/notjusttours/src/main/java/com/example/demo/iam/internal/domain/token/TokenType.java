package com.example.demo.iam.internal.domain.token;

import java.time.Duration;

/**
 * The kind of single-use, time-limited token issued for a {@code User}. Unifies the Go
 * {@code EmailVerificationToken} / {@code PasswordResetToken} into one discriminator. Each kind carries
 * its own time-to-live, since a reset link should be shorter-lived than a verification link.
 */
public enum TokenType {

    /** Confirms ownership of an email address after signup / email change. */
    EMAIL_VERIFICATION(Duration.ofHours(24)),

    /** Authorizes a password reset for a forgotten password. */
    PASSWORD_RESET(Duration.ofHours(1)),

    /**
     * Confirms ownership of the NEW address in a sign-in email change. Its own type, deliberately: a
     * signup-activation token and a move-the-account token must never be interchangeable, and
     * {@code Token.consume} checks the type.
     */
    EMAIL_CHANGE(Duration.ofHours(24));

    private final Duration ttl;

    TokenType(Duration ttl) {
        this.ttl = ttl;
    }

    /** How long a freshly issued token of this kind stays valid. */
    Duration ttl() {
        return ttl;
    }
}
