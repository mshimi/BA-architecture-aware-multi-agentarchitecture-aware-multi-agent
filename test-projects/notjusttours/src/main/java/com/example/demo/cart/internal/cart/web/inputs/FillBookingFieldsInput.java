package com.example.demo.cart.internal.cart.web.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * Body for filling a cart item's booking fields ({@code PATCH /api/cart/items/{itemId}/booking-fields}). Each
 * {@link Answer} targets one field slot: {@code participantIndex} is {@code null} for a PER_BOOKING field, the
 * 0-based participant slot (adults first, then children) for a PER_PARTICIPANT field. Only the provided slots are
 * updated; omitted slots keep their current value. Invalid values are accepted (the response marks them
 * {@code valid = false}) — this endpoint records answers, it does not gate on validity.
 */
public record FillBookingFieldsInput(@NotNull List<@Valid Answer> answers) {

    public record Answer(@NotNull UUID fieldId, Integer participantIndex, String value) {
    }
}
