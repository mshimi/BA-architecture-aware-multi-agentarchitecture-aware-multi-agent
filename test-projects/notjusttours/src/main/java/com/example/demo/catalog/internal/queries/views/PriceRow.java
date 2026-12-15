package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracket;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleStatus;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Read-side row for a commercials price rule — the raw projection of an {@code excursion_price_rules} row
 * (produced by {@code PriceViewJooqRepository}), before the web mapper turns it into a {@code PriceView}. One
 * type covers both pricing shapes: {@code pricePerPerson} (Shared, per-person) <em>or</em> {@code brackets}
 * (Private, group brackets) — the other is null/empty. Amounts stay as domain {@link Money} here; the mapper
 * flattens them to the presentation shape. Windows are flattened to their date bounds (open end = null).
 */
public record PriceRow(
        UUID id,
        UUID excursionId,
        LocalDate departureFrom,
        LocalDate departureTill,
        LocalDate bookingFrom,
        LocalDate bookingTill,
        List<String> startTimes,
        Integer priority,
        PriceRuleStatus status,
        Money pricePerPerson,
        List<GroupBracket> brackets,
        Instant createdAt,
        Instant deactivatedAt,
        UUID createdBy,
        UUID updatedBy) {
}