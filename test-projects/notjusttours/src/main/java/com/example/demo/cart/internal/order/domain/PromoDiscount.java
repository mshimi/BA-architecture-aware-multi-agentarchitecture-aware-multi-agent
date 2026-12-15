package com.example.demo.cart.internal.order.domain;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * A validated promo resolved to a concrete discount on an order — the granted {@code percentage}, its
 * {@code promoCodeId}, and the {@code total} it takes off. The total is pure math: each eligible line's sales
 * (already in the order's charge currency) is discounted by {@code percentage} and rounded to the currency's
 * fraction digits, then summed. No ports — the caller supplies the eligible line sales it gathered.
 */
public record PromoDiscount(UUID promoCodeId, int percentage, BigDecimal total) {

    /** The discount of {@code percentage}% across {@code eligibleLineSales} (each in {@code currency}). */
    public static PromoDiscount of(UUID promoCodeId, int percentage, List<BigDecimal> eligibleLineSales,
            Currency currency) {
        return of(promoCodeId, percentage, eligibleLineSales, currency, null, null);
    }

    /**
     * The same discount, trimmed to {@code maxDiscount} when the code carries a ceiling.
     *
     * <p>The cap is applied to the <em>order</em> total, not per line: a code advertised as "up to €50 off"
     * promises a ceiling on the booking, and capping each line separately would give away a multiple of it.
     *
     * <p>A cap quoted in a different currency than the order is charged in is <b>ignored</b> rather than
     * converted — this is the domain, which holds no rates, and inventing one here would silently trim a real
     * customer's discount by a made-up number. The uncapped discount is the promise that was shown at checkout.
     */
    public static PromoDiscount of(UUID promoCodeId, int percentage, List<BigDecimal> eligibleLineSales,
            Currency currency, BigDecimal maxDiscount, Currency capCurrency) {
        BigDecimal total = eligibleLineSales.stream()
                .map(sales -> sales.multiply(BigDecimal.valueOf(percentage))
                        .divide(BigDecimal.valueOf(100), currency.fractionDigits(), RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (maxDiscount != null && capCurrency == currency && total.compareTo(maxDiscount) > 0) {
            total = maxDiscount.setScale(currency.fractionDigits(), RoundingMode.HALF_UP);
        }
        return new PromoDiscount(promoCodeId, percentage, total);
    }
}
