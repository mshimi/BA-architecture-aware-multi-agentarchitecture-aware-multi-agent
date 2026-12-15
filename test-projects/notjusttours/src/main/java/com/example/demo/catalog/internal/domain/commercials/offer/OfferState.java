package com.example.demo.catalog.internal.domain.commercials.offer;

/**
 * The lifecycle state of an offer, for display. Three states are derived from the booking window relative to
 * today ({@link #SCHEDULED} before it opens, {@link #ACTIVE} while open, {@link #EXPIRED} after it closes);
 * {@link #DISABLED} is the manual withdraw override. (The state is computed on read rather than persisted — the
 * excursion carries only a {@code disabled} flag — so no scheduler is needed to keep it fresh.)
 */
public enum OfferState {
    SCHEDULED,
    ACTIVE,
    EXPIRED,
    DISABLED
}
