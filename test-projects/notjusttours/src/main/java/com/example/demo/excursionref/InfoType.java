package com.example.demo.excursionref;

/**
 * The kind of reusable {@code InfoItem} phrase — the "better name" unifying inclusions, exclusions,
 * what-to-bring and notices into one aggregate distinguished by this type (ported from yalla's
 * {@code InfoItemTypeCode}).
 */
public enum InfoType {

    /** What's included in the excursion price. */
    INCLUSION("What's included"),

    /** What's not included. */
    EXCLUSION("Not included"),

    /** What guests should bring. */
    WHAT_TO_BRING("What to bring"),

    /** An important notice. */
    NOTICE("Important notice");

    private final String displayName;

    InfoType(String displayName) {
        this.displayName = displayName;
    }

    /** Human-readable label for the type. */
    public String displayName() {
        return displayName;
    }
}
