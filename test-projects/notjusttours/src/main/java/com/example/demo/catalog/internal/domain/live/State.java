package com.example.demo.catalog.internal.domain.live;

/**
 * The lifecycle state of a {@link LiveExcursion} projection row — a value object.
 *
 * <p>A row is {@link #LIVE} while its excursion is publicly sellable and {@link #REMOVED} once it no longer is
 * (unpublished, unpriced, or out of its rate window). The row is kept rather than deleted so its editorial and
 * historical fields survive; only the state flips.
 */
public enum State {

    /** Publicly sellable — visible in the storefront. */
    LIVE,

    /** No longer sellable — retained but hidden from the storefront. */
    REMOVED
}