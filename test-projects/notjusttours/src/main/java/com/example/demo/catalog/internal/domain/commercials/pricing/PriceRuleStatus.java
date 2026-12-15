package com.example.demo.catalog.internal.domain.commercials.pricing;

/**
 * Whether a {@link PriceRule} is currently in effect. A rule is immutable and never deleted — retiring it flips
 * it to {@link #INACTIVE} (kept, with its {@code deactivatedAt}, so the rules themselves are the price history).
 * Each constant carries a human-readable {@link #displayName()} for the admin UI.
 */
public enum PriceRuleStatus {

    /** Live: eligible to price a booking. */
    ACTIVE("Active"),

    /** Retired: kept for history but never priced against. */
    INACTIVE("Inactive");

    private final String displayName;

    PriceRuleStatus(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether this is the live state. */
    public boolean isActive() {
        return this == ACTIVE;
    }
}
