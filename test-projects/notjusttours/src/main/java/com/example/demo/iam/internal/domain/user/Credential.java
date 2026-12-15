package com.example.demo.iam.internal.domain.user;

import com.example.demo.iam.SignupSource;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * How a user authenticates: the identity {@link SignupSource provider} plus the matching proof — a
 * bcrypt password hash for email signups, or the identity details taken from the OAuth payload
 * (provider user id, email, name) for Google / Apple.
 *
 * <p>Use the {@link #emailPassword} / {@link #oauth} factories — they construct the two valid shapes.
 */
@Embeddable
public record Credential(

        @Enumerated(EnumType.STRING)
        @Column(name = "signup_source")
        SignupSource source,

        /** bcrypt hash — set for email signups, null for OAuth. */
        @Column(name = "password_hash")
        String passwordHash,

        /** OAuth subject ("sub") — set for Google / Apple, null for email. */
        @Column(name = "provider_user_id")
        String providerUserId,

        /** Email from the OAuth payload — null for email signups. */
        @Column(name = "provider_email")
        String providerEmail,

        /** Display name from the OAuth payload — null for email signups. */
        @Column(name = "provider_name")
        String providerName) {

    public Credential {
        if (source == null) {
            throw new IllegalArgumentException("signup source must not be null");
        }
    }

    /** An email + password credential. */
    public static Credential emailPassword(String passwordHash) {
        return new Credential(SignupSource.EMAIL, passwordHash, null, null, null);
    }

    /**
     * A copy of this email credential with a new bcrypt hash — used by the password reset / change flows.
     *
     * @throws IllegalStateException if this is an OAuth credential (those have no password to change)
     */
    public Credential withPasswordHash(String newPasswordHash) {
        if (source != SignupSource.EMAIL) {
            throw new IllegalStateException("only email-password accounts have a password to change");
        }
        return emailPassword(newPasswordHash);
    }

    /** A federated credential built from a Google / Apple OAuth payload. */
    public static Credential oauth(SignupSource source, String providerUserId, String providerEmail, String providerName) {
        return new Credential(source, null, providerUserId, providerEmail, providerName);
    }
}