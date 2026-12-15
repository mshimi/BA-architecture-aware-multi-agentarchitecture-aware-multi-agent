package com.example.demo.catalog.internal.domain.commercials.schedule;

/**
 * The persisted discriminator for a {@link Pattern}: {@link #DAILY} (runs every date), {@link #WEEKLY} (a
 * fixed set of weekdays, optionally every N weeks) or {@link #EXPLICIT_DATES} (a fixed set of dates).
 */
public enum PatternKind {
    DAILY,
    WEEKLY,
    EXPLICIT_DATES
}
