package com.example.demo.catalog.internal.domain.commercials.schedule;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import jakarta.persistence.Embeddable;
import java.time.Duration;
import java.time.Instant;

/**
 * When a departure may be booked relative to "now": a lead-time cutoff (a booking must be made at least
 * {@code leadHours} before departure) and an optional horizon (at most {@code horizonDays} ahead).
 *
 * <p>Distinct from {@code pricing.BookingWindow} — this one carries a lead time + horizon in days, whereas the
 * pricing window bounds booking <em>dates</em>. Each context keeps the invariants it needs. Embedded on the
 * schedule (columns declared by the entity via {@code @AttributeOverride}); {@code leadHours} is always present,
 * so the embeddable never reads back as {@code null}.
 */
@Embeddable
public record BookingWindow(int leadHours, Integer horizonDays) {

    /** The booking cutoff used when none is supplied — one week. */
    public static final int DEFAULT_LEAD_HOURS = 168;

    public BookingWindow {
        if (leadHours < 0) {
            throw new CommercialsException.InvalidSchedule("lead hours must not be negative");
        }
        if (horizonDays != null && horizonDays <= 0) {
            throw new CommercialsException.InvalidSchedule("horizon days must be positive when set");
        }
    }

    /** Build a window, applying {@link #DEFAULT_LEAD_HOURS} when {@code leadHours} is null. */
    public static BookingWindow of(Integer leadHours, Integer horizonDays) {
        return new BookingWindow(leadHours == null ? DEFAULT_LEAD_HOURS : leadHours, horizonDays);
    }

    /**
     * Whether a booking made at {@code now} may run at {@code departure}: the departure must be at least
     * {@code leadHours} away and (if a horizon is set) at most {@code horizonDays} away.
     */
    public boolean allowsBooking(Instant now, Instant departure) {
        if (departure.isBefore(now.plus(Duration.ofHours(leadHours)))) {
            return false;
        }
        return horizonDays == null || !departure.isAfter(now.plus(Duration.ofDays(horizonDays)));
    }
}
