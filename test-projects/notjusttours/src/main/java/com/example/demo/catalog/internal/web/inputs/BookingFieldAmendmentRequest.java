package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Body for setting the excursion's booking-field amendment rule: whether guests may still change the answers
 * they gave at checkout, and the cut-off in hours before the trip starts.
 *
 * <p>{@code hoursBeforeStart} is optional — omitting it applies the platform default
 * ({@value BookingFieldAmendment#DEFAULT_HOURS_BEFORE_START} hours) — and is capped at a year, since a cut-off
 * longer than the booking horizon would deny every amendment while claiming to allow them.
 */
public record BookingFieldAmendmentRequest(
        @NotNull(message = "policy is required") BookingFieldAmendment.Policy policy,
        @PositiveOrZero(message = "hoursBeforeStart must not be negative")
        @Max(value = 8760, message = "hoursBeforeStart must not exceed a year")
        Integer hoursBeforeStart) {

    /** The domain rule; an omitted {@code hoursBeforeStart} falls back to the platform default. */
    public BookingFieldAmendment toAmendment() {
        return new BookingFieldAmendment(policy,
                hoursBeforeStart == null ? BookingFieldAmendment.DEFAULT_HOURS_BEFORE_START : hoursBeforeStart);
    }
}
