package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfigStatus;
import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

/**
 * Presentation view of an excursion's commercial {@code CommercialConfig} for the admin portal — the per-excursion
 * policy for how competing prices/offers resolve ({@link #conflict} / {@link #offer}) plus the showcase "from"
 * price settings ({@link #referencePax} it is quoted for, {@link #rateWindowDays} it is scanned over). One config
 * per excursion (keyed by {@link #excursionId}). {@code @JsonInclude(NON_NULL)} omits any unset field.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExcursionConfigView(
        // ── Identity ──
        UUID excursionId,

        // ── Resolution strategies ──
        ConflictStrategy conflict,
        OfferStrategy offer,

        // ── Showcase "from" price settings ──
        Integer referencePax,
        Integer rateWindowDays,

        // ── Lifecycle / audit ──
        CommercialConfigStatus status,
        Boolean active,
        Instant updatedAt) {
}