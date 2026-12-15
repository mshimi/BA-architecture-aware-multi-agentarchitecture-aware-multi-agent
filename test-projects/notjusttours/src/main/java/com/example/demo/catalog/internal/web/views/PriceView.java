package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleStatus;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.Builder;

/**
 * Presentation view of a commercials {@code PriceRule} for the admin portal — one type covering both pricing
 * shapes: per-person (Shared) fills {@link #pricePerPerson}, group-brackets (Private) fills {@link #brackets}.
 * A shape fills only the fields that apply and leaves the rest {@code null}; {@code @JsonInclude(NON_NULL)} then
 * omits the unset fields. Amounts are the supplier NET price in {@link #currency}; windows are flattened to their
 * date bounds (an open/unbounded end reads back {@code null}).
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PriceView(
        // ── Identity ──
        UUID id,
        UUID excursionId,

        // ── Windows (open/unbounded bounds read back null) ──
        LocalDate departureFrom,
        LocalDate departureTill,
        LocalDate bookingFrom,
        LocalDate bookingTill,
        List<String> startTimes,

        // ── Resolution / lifecycle ──
        Integer priority,
        PriceRuleStatus status,
        Boolean active,

        // ── Pricing (per-person OR group brackets) ──
        Currency currency,
        BigDecimal pricePerPerson,
        List<GroupBracket> brackets,

        // ── Audit ──
        Instant createdAt,
        Instant deactivatedAt,
        // ── Audit (who created / retired the rule; null = a system path or a pre-audit row) ──
        UUID createdBy,
        UUID retiredBy) {

    /**
     * One group-price bracket ({@code paxTo} {@code null} = open upper end): a flat whole-group {@code basePrice}
     * plus an optional per-head {@code pricePerPerson} (both in the rule's currency), priced as
     * {@code basePrice + pricePerPerson × pax}.
     */
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GroupBracket(int paxFrom, Integer paxTo, BigDecimal basePrice, BigDecimal pricePerPerson, int sortOrder) {
    }
}