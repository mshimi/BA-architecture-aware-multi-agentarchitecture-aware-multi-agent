package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import java.util.Map;

/**
 * An at-a-glance overview of the whole excursion catalog for the admin dashboard — computed with aggregate SQL
 * (one small set of {@code count} queries) rather than derived from a page of results. Every breakdown map is
 * <em>complete</em>: it carries an entry for each enum value (0 when none), so a client never has to guess at
 * missing keys.
 *
 * @param total                  total number of excursions
 * @param byStatus               count per {@link ExcursionStatus} (draft / pending / published / unpublished / rejected)
 * @param byType                 count per {@link ExcursionType} (shared / private)
 * @param byTransferRequirement  count per {@link TransferRequirement} (required / optional / unavailable)
 * @param limited                how many are flagged "limited spots"
 * @param childrenAllowed        how many allow children
 * @param suppliers              number of distinct suppliers that own at least one excursion
 */
public record ExcursionStats(
        long total,
        Map<ExcursionStatus, Long> byStatus,
        Map<ExcursionType, Long> byType,
        Map<TransferRequirement, Long> byTransferRequirement,
        long limited,
        long childrenAllowed,
        long suppliers) {
}
