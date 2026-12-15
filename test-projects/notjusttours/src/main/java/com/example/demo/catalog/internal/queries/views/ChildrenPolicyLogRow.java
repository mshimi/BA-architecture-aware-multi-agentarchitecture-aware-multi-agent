package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read-side row for one entry of the children-policy history — the projection of a
 * {@code children_policy_log_entries} row (produced by {@code LogViewJooqRepository}). One row per policy that
 * has ever been added to the excursion; a removed/replaced policy keeps its row with {@code active=false}.
 * Bands reuse {@link ExcursionRow.ChildrenPolicy.AgeBand}, the same read type the excursion detail serves.
 */
public record ChildrenPolicyLogRow(
        UUID id,
        UUID excursionId,
        String name,
        ChildrenPolicyUsage usage,
        List<ExcursionRow.ChildrenPolicy.AgeBand> bands,
        boolean active,
        Instant createdAt,
        Instant deactivatedAt) {
}
