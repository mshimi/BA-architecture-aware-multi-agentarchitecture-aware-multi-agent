package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfig;
import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfigStatus;
import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import java.time.Instant;
import java.util.UUID;

/**
 * Read-side row for an excursion's commercial config — the raw projection of an {@code excursion_commercial_configs}
 * row (produced by {@code ConfigViewJooqRepository}), before the web mapper turns it into an
 * {@code ExcursionConfigView}. {@code referencePax} / {@code rateWindowDays} are already coerced to their domain
 * defaults (a null/non-positive stored value reads back as the default), so both are always {@code >= 1} here —
 * matching {@code CommercialConfig}'s own read semantics.
 *
 * <p>There is exactly one config per excursion, and an excursion without a persisted row falls back to
 * {@link #defaults} (the never-null policy), for which {@code updatedAt} is null (it was never saved).
 */
public record ConfigRow(
        UUID excursionId,
        ConflictStrategy conflict,
        OfferStrategy offer,
        int referencePax,
        int rateWindowDays,
        CommercialConfigStatus status,
        Instant updatedAt) {

    /** The effective config when the excursion has no persisted row: the domain defaults, never saved (no {@code updatedAt}). */
    public static ConfigRow defaults(UUID excursionId) {
        CommercialConfig d = CommercialConfig.defaults(excursionId);
        return new ConfigRow(excursionId, d.conflict(), d.offer(), d.referencePax(), d.rateWindowDays(), d.status(), null);
    }
}
