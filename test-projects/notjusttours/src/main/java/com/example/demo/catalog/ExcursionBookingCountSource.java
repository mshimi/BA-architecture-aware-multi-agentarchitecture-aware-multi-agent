package com.example.demo.catalog;

import java.util.UUID;

/**
 * The booking-count SPI the catalog's live projection reads its REAL booking figure through — implemented
 * by the {@code fulfilment} module. The direction is deliberately inverted, exactly like
 * {@link ExcursionRatingSource}: fulfilment already depends on the catalog, so the catalog depending on
 * fulfilment directly would close a module cycle; owning the interface here keeps the count source a
 * pluggable downstream.
 *
 * <p>When no implementation is on the classpath the real figure stays zero and the storefront shows the
 * curated figure alone, exactly as before fulfilment fed anything. Freshness rides the recomputes the
 * projection already has (commercials changes, sold-seat changes, the nightly sweep) — a booked trip does
 * not need its own trigger, because a booking always moves sold seats too.
 */
public interface ExcursionBookingCountSource {

    /** How many times the excursion was actually booked — trips the customer holds, got, or missed. */
    int bookingCountFor(UUID excursionId);
}
