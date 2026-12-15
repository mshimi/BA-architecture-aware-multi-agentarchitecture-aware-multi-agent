package com.example.demo.catalog.internal.domain.excursion.classification;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import java.io.Serializable;
import java.util.Objects;

/**
 * Whether a guest may still change the booking-field answers they gave at checkout (their flight number, room
 * number, traveller names, …) and how close to the trip they may do it: a {@link Policy} plus the cut-off in
 * {@code hoursBeforeStart}. Two values that are only meaningful together — a deadline says nothing when
 * amendment is denied — so they are one value object in one column, not two loose fields.
 *
 * <p>Every excursion has one: the {@link #defaults() default} is {@link Policy#ALLOWED} up to
 * {@value #DEFAULT_HOURS_BEFORE_START} hours before the trip starts, which is what an excursion registered
 * without an explicit choice gets and what rows created before this existed were backfilled to.
 *
 * <p>Persisted as a JSON element of {@link ExcursionRefAssignments} — a plain record, not {@code @Embeddable}:
 * an embeddable inside a {@code @JdbcTypeCode(JSON)} column routes Hibernate through its structured-JSON
 * serializer instead of the Jackson {@code FormatMapper}, which mis-maps our value objects.
 */
public record BookingFieldAmendment(Policy policy, int hoursBeforeStart) implements Serializable {

    /** The default cut-off: a guest may amend until a day before the trip. */
    public static final int DEFAULT_HOURS_BEFORE_START = 24;

    public BookingFieldAmendment {
        Objects.requireNonNull(policy, "policy must not be null");
        if (hoursBeforeStart < 0) {
            throw new ExcursionException.InvalidContent("hoursBeforeStart must not be negative");
        }
    }

    /** Amendment allowed up to {@value #DEFAULT_HOURS_BEFORE_START} hours before the start — every excursion's default. */
    public static BookingFieldAmendment defaults() {
        return new BookingFieldAmendment(Policy.ALLOWED, DEFAULT_HOURS_BEFORE_START);
    }

    /** Whether guests may amend at all (the deadline is only meaningful when they may). */
    public boolean allowed() {
        return policy == Policy.ALLOWED;
    }

    /**
     * Whether an amendment made {@code hoursUntilStart} before the trip is still in time — allowed by policy and
     * no later than the cut-off. A trip already under way ({@code hoursUntilStart <= 0}) is never amendable.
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
