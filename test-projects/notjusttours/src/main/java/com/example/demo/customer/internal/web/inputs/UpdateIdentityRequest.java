package com.example.demo.customer.internal.web.inputs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Body for {@code PATCH /api/customer/profile/identity} — the customer's own name and personal details.
 *
 * <p><strong>Replaces the whole identity block.</strong> Every field is sent; an omitted optional field
 * <em>clears</em> the stored value rather than leaving it alone. A form that renders the block and submits it
 * back therefore behaves correctly, and there is no ambiguity between "not sent" and "set to null" — which
 * plain JSON cannot express anyway.
 *
 * <p>The email is deliberately <strong>not</strong> here. The profile's copy is not the source of truth —
 * {@code iam} owns the address, and writing it here would change the copy while leaving the account's real
 * address untouched, which is worse than not offering it. See {@code CustomerController} for the capability
 * flag that tells a client whether an email change is possible at all.
 *
 * <p>The name pattern accepts letters in any script plus the marks real names carry — spaces, hyphens,
 * apostrophes, full stops. It rejects digits and control characters, which in this field are either a mistake
 * or an injection attempt, never a name.
 */
public record UpdateIdentityRequest(

        @NotBlank(message = "firstName is required")
        @Size(max = 100, message = "firstName must not exceed 100 characters")
        @Pattern(regexp = NAME, message = "firstName must not contain digits or control characters")
        String firstName,

        /**
         * Required on this path. Registration may leave it null — a provider that hands back one name is not
         * the customer making a claim — but a traveller editing their own record states it in full, because
         * this name goes on a voucher and onto a supplier's manifest.
         */
        @NotBlank(message = "lastName is required")
        @Size(max = 100, message = "lastName must not exceed 100 characters")
        @Pattern(regexp = NAME, message = "lastName must not contain digits or control characters")
        String lastName,

        /** ISO 3166-1 alpha-2, case-insensitive. Omitting it clears the stored nationality. */
        @Pattern(regexp = "^[A-Za-z]{2}$", message = "nationality must be a 2-letter ISO country code")
        String nationality,

        /**
         * Must be in the past. Not bounded further here: an age minimum is a booking rule that belongs to the
         * excursion being booked, not to whether somebody may record their birthday.
         */
        @Past(message = "birthdate must be in the past")
        LocalDate birthdate) {

    /** Letters in any script, plus space, hyphen, apostrophe and full stop. No digits, no control characters. */
    static final String NAME = "^[\\p{L}\\p{M}][\\p{L}\\p{M} .'\\-]*$";
}
