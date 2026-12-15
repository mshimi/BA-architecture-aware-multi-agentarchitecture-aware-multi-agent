package com.example.demo.catalog.internal.domain.commercials.pricing;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;

/**
 * The optional range of booking dates a price rule is bookable within. Both bounds are optional ({@code null}
 * = unbounded on that side) — a rule may restrict when it can be booked, or leave it open. A value object that
 * owns the "does this booking date fall inside?" check. Embedded on the rule (columns declared by the entity via
 * {@code @AttributeOverride}); when both bounds are absent the whole embeddable reads back as {@code null}.
 */
@Embeddable
public record BookingWindow(LocalDate from, LocalDate till) {

    public BookingWindow {
        if (from != null && till != null && till.isBefore(from)) {
            throw new CommercialsException.InvalidPriceRule("booking window end is before its start");
        }
    }

    public boolean isUnbounded() {
        return from == null && till == null;
    }

    /** Whether the window includes the given booking date. */
    public boolean covers(LocalDate date) {
        if (from != null && date.isBefore(from)) {
            return false;
        }
        return till == null || !date.isAfter(till);
    }
}
