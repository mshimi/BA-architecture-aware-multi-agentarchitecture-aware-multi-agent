package com.example.demo.catalog.internal.domain.excursion;

/**
 * How an excursion is structured and priced — the {@code catalog} module's hub enum. Almost everything
 * type-dependent (pricing shape, group brackets, child age bands) keys off this, and <em>changing</em> it
 * cascades: an {@code ExcursionTypeChanged} event deactivates the excursion's price rules (the cost formula
 * differs per type). See {@code doc/catalog-module-design.md} §5.
 *
 * <p>The helper methods state the rules once, so pricing/availability/readiness code reads as intent
 * ({@code if (type.usesGroupBrackets())}) rather than re-deriving them from a bare enum check.
 */
public enum ExcursionType {

    /**
     * Per-person pricing: {@code total = pricePerPerson × pax}. No group brackets; children are priced via
     * the {@code ChildrenPolicy} age bands. (Go called this {@code components}/{@code shared}.)
     */
    SHARED("Shared"),

    /**
     * Group pricing via pax brackets: {@code total = bracket.basePrice + pricePerPerson × pax} (or the
     * declining per-person bracket shape). At least one group bracket is required per active price rule;
     * children count as full pax and pay the per-person price (age bands do not apply).
     */
    PRIVATE("Private");

    private final String displayName;

    ExcursionType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** {@code true} for {@link #PRIVATE}: an active price rule must carry group pax brackets. */
    public boolean usesGroupBrackets() {
        return this == PRIVATE;
    }

    /** {@code true} for {@link #SHARED}: the base cost is {@code pricePerPerson × pax}. */
    public boolean pricedPerPerson() {
        return this == SHARED;
    }

    /** {@code true} for {@link #SHARED}: {@code ChildrenPolicy} age bands are meaningful (PRIVATE children pay full). */
    public boolean childAgeBandsApply() {
        return this == SHARED;
    }
}