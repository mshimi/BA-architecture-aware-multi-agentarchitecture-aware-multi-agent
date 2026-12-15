package com.example.demo.catalog.internal.domain.commercials.config;

/**
 * Whether an excursion's {@link CommercialConfig} is currently in effect. A live config drives price/offer
 * resolution; retiring it flips it to {@link #INACTIVE}, at which point the excursion falls back to the platform
 * {@link CommercialConfig#defaults defaults} until a new config is set. Each constant carries a human-readable
 * {@link #displayName()} for the admin UI.
 */
public enum CommercialConfigStatus {

    /** Live: this config's strategies are used to resolve prices and offers. */
    ACTIVE("Active"),

    /** Retired: kept for the record but ignored — resolution falls back to the defaults. */
    INACTIVE("Inactive");

    private final String displayName;

    CommercialConfigStatus(String displayName) {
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
