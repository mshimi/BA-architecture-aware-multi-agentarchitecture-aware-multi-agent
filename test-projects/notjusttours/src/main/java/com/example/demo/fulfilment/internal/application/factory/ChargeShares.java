package com.example.demo.fulfilment.internal.application.factory;

import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * Splits what the customer was <strong>actually charged</strong> across the parts of one order line — a
 * transfer's rides, an excursion and its pickup — in proportion to the prices those parts were quoted at.
 *
 * <p>Why this exists: a service is priced in the supplier's currency and charged in the customer's. Storing a
 * part's sales at its quoted figure leaves a booking whose parts and whole are in different currencies, and
 * every later subtraction — above all a cancellation refund — then silently mixes them. Sales is what the
 * customer pays, so it is kept in the currency they paid in, and the quoted figures survive as the frozen
 * breakdowns, which is where the pricing record belongs.
 *
 * <p>The quoted prices are used only as <em>weights</em>: no rate is applied and none is stored, so this is not
 * FX. The parts sum back to the charge exactly ({@link Money#allocate(int...)}, largest-remainder), so no part
 * of what was charged can go missing between them.
 */
final class ChargeShares {

    private ChargeShares() {
    }

    /**
     * A charge-currency net restated in EUR at the processor's settlement rate — the ONE place fulfilment
     * multiplies by a rate, and only ever by Stripe's own ({@code presentment × rate = settlement}), never a
     * rate table. {@code null} in, {@code null} out: no rate means the EUR figure is simply not recorded.
     */
    static BigDecimal toEur(BigDecimal amount, BigDecimal eurRate) {
        return amount == null || eurRate == null ? null
                : amount.multiply(eurRate).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    /**
     * The charge split in proportion to {@code weights}, aligned with them. A {@code null} charge splits into
     * nulls (nothing was settled to share out); parts with no quoted price weigh nothing and get zero. Where no
     * part carries a price at all, the charge is shared equally rather than lost.
     */
    static Money[] split(Money charged, List<Money> weights) {
        Money[] shares = new Money[weights.size()];
        if (charged == null) {
            return shares;
        }
        if (weights.size() == 1) {
            shares[0] = charged; // one part carries the whole line — no apportionment to get wrong
            return shares;
        }

        int[] ratios = ratios(weights);
        boolean anyWeight = false;
        for (int ratio : ratios) {
            anyWeight |= ratio > 0;
        }
        if (!anyWeight) {
            return charged.allocate(weights.size());
        }
        return charged.allocate(ratios);
    }

    /**
     * The weights as whole-number ratios in their own minor units, scaled down together if the largest would not
     * fit an {@code int} — only the proportions matter, so scaling changes nothing about the split.
     */
    private static int[] ratios(List<Money> weights) {
        long[] minorUnits = new long[weights.size()];
        long max = 0;
        for (int i = 0; i < weights.size(); i++) {
            Money weight = weights.get(i);
            minorUnits[i] = weight == null || weight.isNegative() ? 0
                    : weight.amount().movePointRight(weight.currency().fractionDigits()).longValue();
            max = Math.max(max, minorUnits[i]);
        }
        long scale = max <= Integer.MAX_VALUE ? 1 : BigDecimal.valueOf(max)
                .divide(BigDecimal.valueOf(Integer.MAX_VALUE), java.math.RoundingMode.CEILING).longValue();

        int[] ratios = new int[minorUnits.length];
        for (int i = 0; i < minorUnits.length; i++) {
            ratios[i] = (int) (minorUnits[i] / scale);
        }
        return ratios;
    }
}
