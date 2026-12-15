package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferState;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.Builder;

/**
 * Presentation view of a commercials {@code Offer} for the admin portal. The discount value depends on
 * {@link #kind}: {@link #percent} for PERCENTAGE_DISCOUNT / EARLY_BOOKING, {@link #amount} (+ {@link #currency})
 * for FIXED_PRICE / MINUS_PRICE, and {@link #daysBefore} for EARLY_BOOKING; the mapper fills only what applies
 * and {@code @JsonInclude(NON_NULL)} omits the rest. Both windows are fully closed. {@link #disabled} is the
 * persisted kill switch; {@link #state} is the display state derived as of "today".
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OfferView(
        // ── Identity ──
        UUID id,
        UUID excursionId,
        OfferKind kind,

        // ── Discount value (by kind) ──
        Integer percent,
        BigDecimal amount,
        Currency currency,
        Integer daysBefore,

        // ── Windows ──
        LocalDate departureFrom,
        LocalDate departureTill,
        LocalDate bookingFrom,
        LocalDate bookingTill,
        List<String> startTimes,

        // ── Resolution / lifecycle ──
        Integer priority,
        Boolean disabled,
        OfferState state,

        // ── Audit ──
        Instant createdAt,
        /** Who launched the offer (admin user id); null on rows written before the audit columns existed. */
        UUID createdBy,
        /** Who withdrew it — only present on withdrawn ({@code disabled}) rows. */
        UUID retiredBy) {
}