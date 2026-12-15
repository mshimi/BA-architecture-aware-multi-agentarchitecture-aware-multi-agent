package com.example.demo.promocode.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The promo code report — how every code (or one code) actually performed, as opposed to how it was configured.
 *
 * <p>Three deliberate choices run through the whole shape:
 *
 * <ul>
 *   <li><b>Money is never summed across currencies.</b> Every total is a list of {@link MoneyTotal}, one per
 *       currency. A single "given away" figure over a mixed-currency estate would be a number that looks
 *       authoritative and means nothing.
 *   <li><b>Reversed use is shown, not netted away.</b> A code that was used 40 times and cancelled 30 is a very
 *       different code from one used 10 times, and netting to 10 hides that.
 *   <li><b>The report says what it cannot see.</b> {@code redemptionsWithoutAmount} counts uses recorded before
 *       the discount amount was captured; while it is above zero the money totals understate, and the reader is
 *       told so rather than left to assume otherwise.
 * </ul>
 */
public final class PromoCodeReport {

    private PromoCodeReport() {
    }

    /** An amount in one currency. The report's only money shape — always in a list, never alone. */
    public record MoneyTotal(Currency currency, BigDecimal amount) {
    }

    /** One code's performance, alongside enough of its configuration to read the numbers in context. */
    public record CodeReportRow(
            UUID id, String code, int percentage, boolean active,
            UUID partnerId, String partnerName, UUID agencyId, String agencyName, UUID batchId,

            /** Configured ceiling, and the counter the resolver enforces against it. */
            Integer maxRedemptions, int redeemedCount,

            /** Uses that still stand, uses given back by a cancellation, and everyone the code reached. */
            long standingRedemptions, long reversedRedemptions, long distinctCustomers,

            /** What the code took off bookings that survived, and what cancellation handed back. */
            List<MoneyTotal> discountGiven, List<MoneyTotal> discountReversed,

            /** While above zero, {@link #discountGiven} covers fewer uses than {@link #standingRedemptions}. */
            long redemptionsWithoutAmount,

            /** Whether the code is reserved for named customers — the report's answer to "who could use this". */
            int reservedForCustomers,

            Instant firstRedeemedAt, Instant lastRedeemedAt, LocalDate bookingFrom, LocalDate bookingTill,
            Instant createdAt) {

        /**
         * Share of the allowance spent, or null when the code is uncapped. Rounded to whole percent.
         *
         * <p>{@code @JsonProperty} is required: this is a derived accessor, not a record component, and Jackson
         * serializes records from their components alone — without it the field silently never reaches the
         * client, which is worse than not offering it.
         */
        @com.fasterxml.jackson.annotation.JsonProperty("usedPercent")
        public Integer usedPercent() {
            if (maxRedemptions == null || maxRedemptions == 0) {
                return null;
            }
            return (int) Math.round(100.0 * redeemedCount / maxRedemptions);
        }
    }

    /** The whole estate: one row per code, plus the totals an admin reads first. */
    public record EstateReport(List<CodeReportRow> codes, Totals totals) {
    }

    /**
     * The headline numbers. {@code codesUsed} rather than a redemption-weighted average is deliberate: with a
     * long tail of never-used batch codes, any average would be dragged to near zero and say nothing.
     */
    public record Totals(int codes, int activeCodes, int codesUsed, long standingRedemptions,
            long reversedRedemptions, long distinctCustomers, List<MoneyTotal> discountGiven,
            List<MoneyTotal> discountReversed, long redemptionsWithoutAmount) {
    }

    /** One code in full: its row, plus every individual use behind those numbers. */
    public record CodeDetailReport(CodeReportRow summary, List<RedemptionLine> redemptions) {
    }

    /** A single use of a code. {@code reversedAt} non-null means the booking was called off. */
    public record RedemptionLine(UUID orderId, UUID customerId, BigDecimal discountAmount, Currency currency,
            Instant redeemedAt, Instant reversedAt) {

        /** Not serialized, and deliberately so: {@code reversedAt} already carries this, and richer. */
        @com.fasterxml.jackson.annotation.JsonIgnore
        public boolean stands() {
            return reversedAt == null;
        }
    }
}
