package com.example.demo.catalog.internal.domain.commercials.schedule;

/**
 * Whether a {@link Schedule} is currently in effect. A schedule is immutable and never deleted — retiring it
 * flips it to {@link #INACTIVE} (kept, with its {@code deactivatedAt}, so the calendar history survives and its
 * seats drop out of the summed allotment). Each constant carries a human-readable {@link #displayName()}.
 */
public enum ScheduleStatus {

    /** Live: its seats count toward the excursion's allotment. */
    ACTIVE("Active"),

    /** Retired: kept for history but contributes no seats. */
    INACTIVE("Inactive");

    private final String displayName;

    ScheduleStatus(String displayName) {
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
