package com.example.demo.markup;

/**
 * Classifies a markup row by which of {@code (serviceType, serviceId, supplierId)} it sets. The resolver
 * walks the scopes from most-specific to least-specific (the specificity ladder), falling back to
 * {@link #DEFAULT} — a synthetic scope, never stored — when no active row matches.
 *
 * <p>Part of the {@code markup} module's public API (module root). Ported from the Go markup module's
 * {@code enums.Scope}.
 */
public enum MarkupScope {

    /** type + service + supplier. */
    EXACT(6, "Excursion (type + service + supplier)"),
    /** type + service. */
    TYPE_SERVICE(5, "Service (type + service)"),
    /** type + supplier. */
    TYPE_SUPPLIER(4, "Supplier within a type"),
    /** supplier only. */
    SUPPLIER(3, "Supplier"),
    /** type only. */
    TYPE(2, "Service type"),
    /** unscoped. */
    GLOBAL(1, "Global"),
    /** synthetic fallback — no active row matched (rank 0 so it never beats a stored row). */
    DEFAULT(0, "Default");

    private final int specificityRank;
    private final String displayName;

    MarkupScope(int specificityRank, String displayName) {
        this.specificityRank = specificityRank;
        this.displayName = displayName;
    }

    /** Higher = more specific. The resolver prefers the matching row with the highest rank. */
    public int specificityRank() {
        return specificityRank;
    }

    /** Human label for the admin UI. */
    public String displayName() {
        return displayName;
    }
}
