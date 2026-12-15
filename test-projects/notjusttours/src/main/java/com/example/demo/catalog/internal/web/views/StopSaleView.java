package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.Builder;

/**
 * Presentation view of a commercials {@code StopSale} for the admin portal — a supplier's instruction to SHUT a
 * set of departures, holding a required {@link #reason} and one or more {@link #periods} (each an inclusive date
 * range with its own start-time slots, or whole-day when it has none). {@code @JsonInclude(NON_NULL)} omits any
 * unset field. Its lifecycle mirrors the other commercial entities ({@link #status} + derived {@link #active}).
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StopSaleView(
        // ── Identity ──
        UUID id,
        UUID excursionId,

        // ── Content ──
        String reason,
        List<Period> periods,

        // ── Lifecycle / audit ──
        StopSaleStatus status,
        Boolean active,
        Instant createdAt,
        Instant deactivatedAt,
        /** Who added the stop-sale (admin user id); null on rows written before the audit columns existed. */
        UUID createdBy,
        /** Who lifted (retired) it — only present on lifted rows. */
        UUID retiredBy) {

    /** One closed span: an inclusive {@code from}..{@code to} range with its shut start-time slots ({@code wholeDay} = no specific slots). */
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Period(LocalDate from, LocalDate to, List<String> startTimes, Boolean wholeDay) {
    }
}