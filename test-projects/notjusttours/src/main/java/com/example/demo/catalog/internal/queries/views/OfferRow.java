package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Read-side row for a commercials offer — the raw projection of an {@code excursion_offers} row (produced by
 * {@code OfferViewJooqRepository}), before the web mapper turns it into an {@code OfferView}. The discount value
 * columns are all present but only some apply per {@link #kind}: {@code percent} for PERCENTAGE_DISCOUNT /
 * EARLY_BOOKING, {@code amount} (domain {@link Money}, null otherwise) for FIXED_PRICE / MINUS_PRICE,
 * {@code daysBefore} for EARLY_BOOKING — the mapper keeps only the applicable ones. Both windows are fully closed.
 * {@code disabled} is the persisted kill switch; the display {@code OfferState} is derived (booking window vs today)
 * in the mapper, not stored here.
 */
public record OfferRow(
        UUID id,
        UUID excursionId,
        OfferKind kind,
        int percent,
        Money amount,
        int daysBefore,
        LocalDate departureFrom,
        LocalDate departureTill,
        LocalDate bookingFrom,
        LocalDate bookingTill,
        List<String> startTimes,
        Integer priority,
        boolean disabled,
        Instant createdAt,
        UUID createdBy,
        UUID updatedBy) {
}