package com.example.demo.cart.internal.cart.web.inputs;

import com.example.demo.cart.internal.cart.web.inputs.FillBookingFieldsInput.Answer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * Body for filling the booking fields of several cart items at once
 * ({@code PATCH /api/cart/booking-fields}). Each {@link Item} targets one cart item by {@code itemId} and carries its
 * answers (same shape as the single-item {@link FillBookingFieldsInput} — {@code participantIndex} is {@code null}
 * for a PER_BOOKING field, the 0-based slot for PER_PARTICIPANT). The request is <strong>all-or-nothing</strong>: if
 * any {@code itemId} is not in the caller's cart the whole call fails without applying the rest.
 */
public record FillCartBookingFieldsInput(@NotNull List<@Valid Item> items) {

    public record Item(@NotNull UUID itemId, @NotNull List<@Valid Answer> answers) {
    }
}
