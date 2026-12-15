package com.example.demo.iam.internal.domain.cleanup;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Fixed time boundaries shared by search, preview and final eligibility checks. */
public record CleanupWindow(
        Instant asOf, int createdWithinHours, int minimumAgeHours) {

    public CleanupWindow {
        Objects.requireNonNull(asOf, "asOf");
        asOf = asOf.truncatedTo(ChronoUnit.MICROS);
        if (createdWithinHours < 1 || createdWithinHours > 8760) {
            throw new IllegalArgumentException(
                    "Creation window must be between 1 and 8760 hours.");
        }
        if (minimumAgeHours < 0 || minimumAgeHours >= createdWithinHours) {
            throw new IllegalArgumentException(
                    "Minimum age must be non-negative and smaller than the creation window.");
        }
    }

    public Instant createdFrom() {
        return asOf.minus(createdWithinHours, ChronoUnit.HOURS);
    }

    public Instant createdThrough() {
        return asOf.minus(minimumAgeHours, ChronoUnit.HOURS);
    }

    public boolean includes(Instant createdAt) {
        return createdAt != null
                && !createdAt.isBefore(createdFrom())
                && !createdAt.isAfter(createdThrough());
    }
}
