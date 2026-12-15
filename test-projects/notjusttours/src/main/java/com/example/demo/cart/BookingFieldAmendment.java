package com.example.demo.cart;

import java.util.Objects;

/**
 * A booking-local snapshot of the excursion's booking-field amendment rule — whether the guest may still change
 * the answers they gave, and the cut-off in hours before the trip starts. A frozen copy owned by the cart (never
 * the catalog's own type), taken when the item is added, so the terms shown at checkout are the terms the guest
 * agrees to even if the supplier changes them before payment.
 *
 * <p>Travels as part of {@link BookingFields} — the rule and the fields it governs are one document, so it
 * reaches the order and the booking without any plumbing of its own. Null on a transfer's fields (the rule is an
 * excursion concept) and on any document frozen before this existed.
 */
public record BookingFieldAmendment(Policy policy, int hoursBeforeStart) {

    /** The platform default an excursion carries unless it says otherwise: amendable until a day before. */
    public static final int DEFAULT_HOURS_BEFORE_START = 24;

    public BookingFieldAmendment {
        Objects.requireNonNull(policy, "policy must not be null");
        if (hoursBeforeStart < 0) {
            throw new IllegalArgumentException("hoursBeforeStart must not be negative");
        }
    }

    /** Amendment allowed up to {@value #DEFAULT_HOURS_BEFORE_START} hours before the start. */
    public static BookingFieldAmendment defaults() {
        return new BookingFieldAmendment(Policy.ALLOWED, DEFAULT_HOURS_BEFORE_START);
    }

    /** Whether guests may amend at all (the cut-off is only meaningful when they may). */
    public boolean allowed() {
        return policy == Policy.ALLOWED;
    }

    /**
     * Whether an amendment made {@code hoursUntilStart} before the trip is still in time — allowed by policy and
     * no later than the cut-off. A trip already under way is never amendable.
     */
    public boolean allowsAmendmentWith(long hoursUntilStart) {
        return allowed() && hoursUntilStart > 0 && hoursUntilStart >= hoursBeforeStart;
    }

    /** Whether guests may change their booking-field answers after booking. */
    public enum Policy {
        ALLOWED,
        DENIED
    }
}
