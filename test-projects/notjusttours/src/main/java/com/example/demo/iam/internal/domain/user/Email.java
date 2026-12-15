package com.example.demo.iam.internal.domain.user;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/**
 * The user's email address as an {@code @Embeddable} domain value object — the persisted, canonical
 * form held by the {@link User} aggregate (mapped to the {@code email} column).
 *
 * <p>Distinct from the boundary {@link com.example.demo.shared.inputs.Email} input VO: this one is the
 * aggregate's own value. It re-validates / normalises through that single source of truth, so a
 * {@code User} can never hold an invalid or non-normalised address — whether built from an input or
 * reconstituted from the database.
 */
@Embeddable
public record Email(

        @Column(name = "email", nullable = false, unique = true)
        String value) {

    public Email {
        // Validate + normalise (trim + lowercase) via the single source of truth.
        value = new com.example.demo.shared.inputs.Email(value).value();
    }

    /** Build from the already-validated boundary input. */
    public static Email of(com.example.demo.shared.inputs.Email input) {
        return new Email(input.value());
    }

    /**
     * A unique, re-registration-freeing replacement for this address, used when an account is deleted:
     * {@code deleted-<userId>-<original>}. The original stays visible for audit, and the {@code userId}
     * keeps it unique even if the same address is registered and deleted again. If the prefixed form
     * would exceed the 254-char limit, it falls back to a synthetic {@code deleted-<userId>@deleted.invalid}
     * (the original is dropped in that rare case to stay valid).
     */
    public Email tombstonedFor(UUID userId) {
        String prefixed = "deleted-" + userId + "-" + value;
        return new Email(prefixed.length() <= com.example.demo.shared.inputs.Email.MAX_LENGTH
                ? prefixed
                : "deleted-" + userId + "@deleted.invalid");
    }
}