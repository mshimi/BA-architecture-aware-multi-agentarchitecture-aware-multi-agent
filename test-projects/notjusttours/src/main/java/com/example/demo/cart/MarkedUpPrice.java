package com.example.demo.cart;

import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * A cost marked up to a sales price: the {@code cost}, the {@code markupPercentage} applied to it, the resulting
 * {@code markupAmount} ({@code cost × percentage / 100}) and the {@code sales} price ({@code cost + markupAmount}).
 * The reusable pricing atom shared by a {@link Breakdown}'s total and each of its lines — per-pax for an excursion,
 * per-way for a transfer. Every amount is {@link Money}, so its currency travels with it.
 */
public record MarkedUpPrice(Money cost, BigDecimal markupPercentage, Money markupAmount, Money sales) {

    /** Apply {@code markupPercentage} (e.g. {@code 15} = 15%) to {@code cost}, deriving the markup amount and sales. */
    public static MarkedUpPrice of(Money cost, BigDecimal markupPercentage) {
        Money markupAmount = cost.percentage(markupPercentage);
        return new MarkedUpPrice(cost, markupPercentage, markupAmount, cost.add(markupAmount));
    }

    /** Combine parts into one total; its percentage is the effective blended rate. Parts must share a currency. */
    public static MarkedUpPrice sum(List<MarkedUpPrice> parts) {
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("a marked-up total needs at least one part");
        }
        Money cost = parts.stream().map(MarkedUpPrice::cost).reduce(Money::add).orElseThrow();
        Money markupAmount = parts.stream().map(MarkedUpPrice::markupAmount).reduce(Money::add).orElseThrow();
        Money sales = parts.stream().map(MarkedUpPrice::sales).reduce(Money::add).orElseThrow();
        BigDecimal percentage = cost.isZero()
                ? BigDecimal.ZERO
                : markupAmount.amount().multiply(BigDecimal.valueOf(100))
                        .divide(cost.amount(), 2, RoundingMode.HALF_UP);
        return new MarkedUpPrice(cost, percentage, markupAmount, sales);
    }
}