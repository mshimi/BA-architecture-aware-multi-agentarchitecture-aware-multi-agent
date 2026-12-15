package com.example.demo.catalog.internal.queries.views;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read-side row for one entry of the cancellation-policy history — the projection of a
 * {@code cancellation_policy_log_entries} row (produced by {@code LogViewJooqRepository}). One row per policy
 * that has ever been set on the excursion; a replaced policy keeps its row with {@code active=false}. Tiers
 * reuse {@link ExcursionRow.Cancellation.Tier}, the same read type the excursion detail serves.
 */
public record CancellationPolicyLogRow(
        UUID id,
        UUID excursionId,
        String name,
        String notes,
        List<ExcursionRow.Cancellation.Tier> tiers,
        boolean active,
        Instant createdAt,
        Instant deactivatedAt) {
}
