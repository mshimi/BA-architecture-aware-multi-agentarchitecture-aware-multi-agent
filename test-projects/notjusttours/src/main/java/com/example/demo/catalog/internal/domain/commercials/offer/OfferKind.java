package com.example.demo.catalog.internal.domain.commercials.offer;

/**
 * The persisted discriminator for an {@link OfferType}: a percentage off, a fixed override price, a fixed
 * deduction, or an early-booking percentage gated by a minimum lead time.
 */
public enum OfferKind {
    PERCENTAGE_DISCOUNT,
    FIXED_PRICE,
    MINUS_PRICE,
    EARLY_BOOKING
}
