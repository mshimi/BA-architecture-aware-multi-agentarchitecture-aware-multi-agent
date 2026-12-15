package com.example.demo.catalog.internal.domain.commercials.offer;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import java.time.LocalDate;

/**
 * A closed date range with both bounds required — used for an offer's departure window and its booking window.
 * Unlike the pricing/schedule windows (whose bounds are optional), an offer always has fully closed windows,
 * which also drive its {@link OfferState} lifecycle. A value object.
 */
public record ClosedDateWindow(LocalDate from, LocalDate till) {

    public ClosedDateWindow {
        if (from == null || till == null) {
            throw new CommercialsException.InvalidOffer("both window bounds are required");
        }
        if (till.isBefore(from)) {
            throw new CommercialsException.InvalidOffer("window end is before its start");
        }
    }

    /** Whether the window includes the given date. */
    public boolean covers(LocalDate date) {
        return !date.isBefore(from) && !date.isAfter(till);
    }

    /** Whether the window opens strictly after {@code date} (i.e. not yet open). */
    public boolean startsAfter(LocalDate date) {
        return date.isBefore(from);
    }

    /** Whether the window closed strictly before {@code date} (i.e. already over). */
    public boolean endsBefore(LocalDate date) {
        return date.isAfter(till);
    }
}
