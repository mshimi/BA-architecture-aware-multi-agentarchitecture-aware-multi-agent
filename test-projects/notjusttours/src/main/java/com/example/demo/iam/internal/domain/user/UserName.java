package com.example.demo.iam.internal.domain.user;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * The user's name as an {@code @Embeddable} domain value object — the persisted, canonical form held
 * by the {@link User} aggregate (a {@code first_name} / {@code last_name} pair; last name optional).
 *
 * <p>Distinct from the boundary {@link com.example.demo.shared.inputs.UserName} input VO: this one is
 * the aggregate's own value. It re-validates / normalises through that single source of truth, so a
 * {@code User} can never hold a blank or over-long name — whether built from an input or reconstituted
 * from the database.
 */
@Embeddable
public record UserName(

        @Column(name = "first_name", nullable = false)
        String firstName,

        @Column(name = "last_name")
        String lastName) {

    public UserName {
        // Validate + normalise (trim, blank last name → null) via the single source of truth.
        var validated = new com.example.demo.shared.inputs.UserName(firstName, lastName);
        firstName = validated.firstName();
        lastName = validated.lastName();
    }

    /** Build from the already-validated boundary input. */
    public static UserName of(com.example.demo.shared.inputs.UserName input) {
        return new UserName(input.firstName(), input.lastName());
    }

    /** {@code "First Last"}, or just the first name when there is no last name. */
    public String displayName() {
        return lastName == null ? firstName : firstName + " " + lastName;
    }
}