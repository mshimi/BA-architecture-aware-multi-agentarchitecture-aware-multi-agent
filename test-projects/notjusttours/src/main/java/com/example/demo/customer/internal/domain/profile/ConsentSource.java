package com.example.demo.customer.internal.domain.profile;

/**
 * Where a marketing consent was given — the "how" half of the proof. A regulator asking whether a customer
 * agreed to be marketed to wants to know when <em>and</em> through which action; a timestamp alone says
 * somebody set a flag, which proves nothing.
 */
public enum ConsentSource {

    /** Ticked the marketing box while creating the account. */
    REGISTRATION("Sign-up form"),

    /** Ticked it during checkout. */
    CHECKOUT("Checkout"),

    /** Turned it on themselves in their profile settings. */
    PROFILE_SETTINGS("Profile settings"),

    /** Subscribed through a standalone newsletter form. */
    NEWSLETTER_FORM("Newsletter form"),

    /**
     * Carried over from data that predates consent recording. Not proof of anything — it marks the rows whose
     * provenance is unknown, so they can be found and re-confirmed rather than quietly treated as consented.
     */
    LEGACY_IMPORT("Imported (unverified)");

    private final String displayName;

    ConsentSource(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether this source is real evidence of a customer's choice, as opposed to inherited data. */
    public boolean verified() {
        return this != LEGACY_IMPORT;
    }
}
