package com.example.demo.catalog.internal.domain.commercials.config;

/**
 * Decides how offers combine with the resolved base price. {@link #APPLY_BEST} keeps the single live,
 * matching offer that yields the lowest final price; {@link #NONE} applies no offer; {@link #STACK} folds
 * every live, matching, price-lowering offer in sequence — fixed prices rebase first, then the percentage
 * kinds, then amounts off (resolution in {@code Offers.stacked}). The quote surface still carries one
 * offer id/kind: under STACK it names the largest single contributor while the saving is the combined total.
 */
public enum OfferStrategy {
    APPLY_BEST,
    NONE,
    STACK
}
