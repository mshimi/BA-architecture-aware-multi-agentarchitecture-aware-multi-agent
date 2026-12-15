package com.example.demo.catalog.internal.queries.views;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Read-side row for one entry of the area-transfer history — the projection of an
 * {@code area_transfer_log_entries} row (produced by {@code LogViewJooqRepository}). One row per transfer rule
 * that has ever existed on the excursion: {@code active} says whether the rule is still in effect;
 * a removed rule keeps its row with {@code active=false} and the {@code deactivatedAt} moment.
 */
public record AreaTransferLogRow(
        UUID id,
        UUID excursionId,
        UUID areaId,
        Integer earliestMinutes,
        Integer latestMinutes,
        BigDecimal costAmount,
        Currency costCurrency,
        boolean active,
        Instant createdAt,
        Instant deactivatedAt) {
}
