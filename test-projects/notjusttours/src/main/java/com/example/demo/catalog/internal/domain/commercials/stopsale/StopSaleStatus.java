package com.example.demo.catalog.internal.domain.commercials.stopsale;

/**
 * Whether a {@link StopSale} is currently in effect. A live stop-sale shuts the departures its periods cover;
 * retiring it flips it to {@link #INACTIVE} (kept, with its {@code deactivatedAt}), which re-opens those
 * departures without losing the record. Each constant carries a human-readable {@link #displayName()} for the
 * admin UI.
 */
public enum StopSaleStatus {

    /** Live: its periods shut the departures they cover. */
    ACTIVE("Active"),

    /** Retired: kept for the record but no longer shuts anything. */
    INACTIVE("Inactive");

    private final String displayName;

    StopSaleStatus(String displayName) {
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
