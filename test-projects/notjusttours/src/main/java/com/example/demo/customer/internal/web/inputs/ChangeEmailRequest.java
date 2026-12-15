package com.example.demo.customer.internal.web.inputs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body for {@code PATCH /api/customer/profile/email} — the address the customer is written to.
 *
 * <p>Its own request, and its own endpoint, because it is its own decision: <strong>whether it may be changed
 * at all depends on how the account signs in</strong>, and that rule is enforced in the aggregate
 * ({@code CustomerProfile.changeEmail}), not here. An email + password account is refused — its address is the
 * sign-in identifier — while a social account may correct the address the provider handed us. Folding this
 * into the identity patch would have meant a request that is half-accepted depending on who is asking.
 *
 * <p>Validation here is only the shape: a syntactically valid, length-bounded address. Whether the address is
 * reachable is not something a format check can answer, and the 320-character cap is the RFC's maximum, not a
 * guess — anything longer cannot be a real mailbox.
 */
public record ChangeEmailRequest(

        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid address")
        @Size(max = 320, message = "email must not exceed 320 characters")
        String email) {
}
