package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Read-side row for a commercials stop-sale — the raw projection of an {@code excursion_stop_sales} row plus its
 * {@code excursion_stop_sale_periods} children (produced by {@code StopSaleViewJooqRepository}), before the web
 * mapper turns it into a {@code StopSaleView}. A stop-sale shuts one or more {@link PeriodRow}s (each an inclusive
 * date range with its shut start-time slots, empty = the whole of each day). Lifecycle mirrors the other commercial
 * entities: raw {@code status} here, {@code active} derived in the mapper.
 */
public record StopSaleRow(
        UUID id,
        UUID excursionId,
        String reason,
        List<PeriodRow> periods,
        StopSaleStatus status,
        Instant createdAt,
        Instant deactivatedAt,
        UUID createdBy,
        UUID updatedBy) {

    /** One closed span: an inclusive {@code from}..{@code to} range with its shut start-time slots (empty = whole day). */
    public record PeriodRow(LocalDate from, LocalDate to, List<String> startTimes) {
    }
}