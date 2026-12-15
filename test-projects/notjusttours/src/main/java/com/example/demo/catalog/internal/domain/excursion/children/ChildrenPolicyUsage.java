package com.example.demo.catalog.internal.domain.excursion.children;

/**
 * Which child-pricing role a {@link ChildrenPolicy} fills: the excursion itself, the transfer, or both. An
 * excursion carries at most one policy per role — one covering {@link #BOTH} (or a single role), or two (one
 * per role); overlapping roles are a usage conflict.
 */
public enum ChildrenPolicyUsage {

    EXCURSION("Excursion"),
    TRANSFER("Transfer"),
    BOTH("Both");

    private final String displayName;

    ChildrenPolicyUsage(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether this usage covers the excursion's own child pricing. */
    public boolean coversExcursion() {
        return this == EXCURSION || this == BOTH;
    }

    /** Whether this usage covers the transfer's child pricing. */
    public boolean coversTransfer() {
        return this == TRANSFER || this == BOTH;
    }
}
