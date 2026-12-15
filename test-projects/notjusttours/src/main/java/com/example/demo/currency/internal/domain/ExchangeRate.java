package com.example.demo.currency.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Value object holding a currency's exchange rate relative to the base currency.
 *
 * <p>Ported from the Go {@code currency/domain.ExchangeRate}, but modelled as an immutable
 * {@code @Embeddable} VO rather than a separate entity: a rate has no identity of its own, it is
 * simply <em>part of</em> the owning {@link AppCurrency}'s state. The base currency it was quoted
 * against is stored <strong>inside</strong> the VO ({@link #baseCurrency()}), so a rate always
 * carries the context needed to interpret it.
 *
 * <p><strong>Direction:</strong> {@code 1 unit of baseCurrency = rateToBase units of the owning
 * currency} — units of this currency <em>per one unit of base</em>, matching the converter
 * ({@code amount × rateTo ÷ rateFrom}) and the Go reference. Worked example: base {@code EUR},
 * {@code USD} rate {@code 1.08} ⇒ {@code 1 EUR = 1.08 USD}. (This is also the precision-friendly
 * direction for small-unit currencies — large rates like 65, not 0.0153, under the
 * {@code numeric(19,6)} column.)
 *
 * <p>Invariants enforced in the canonical constructor — an {@code ExchangeRate} can never exist in
 * an invalid state:
 * <ul>
 *   <li>{@code rateToBase} is non-null and, <em>after normalization to the column's 6-decimal
 *       scale</em>, strictly positive — so the VO, the {@code ExchangeRateUpdated} event and the
 *       persisted column always agree, and a rate that would round to zero is rejected instead of
 *       corrupting the row (matching the Go {@code ErrInvalidRate} on {@code rateDecimal <= 0});</li>
 *   <li>{@code baseCurrency} is non-null.</li>
 * </ul>
 *
 * <p>When a rate was last <em>set</em> is tracked on the owning entity ({@code
 * AppCurrency.rateUpdatedAt}), not here: a timestamp inside the VO would leak into its value
 * equality, and two otherwise-identical rates must compare equal.
 */
@Embeddable
public record ExchangeRate(

        @Column(name = "rate_to_base", precision = 19, scale = 6)
        BigDecimal rateToBase,

        @Enumerated(EnumType.STRING)
        @Column(name = "rate_base_currency")
        Currency baseCurrency) {

    /** The column's scale; the VO normalizes to it so in-memory and persisted values never differ. */
    private static final int SCALE = 6;

    public ExchangeRate {
        if (rateToBase == null) {
            throw new IllegalArgumentException("Exchange rate must not be null");
        }
        if (baseCurrency == null) {
            throw new IllegalArgumentException("Exchange rate base currency must not be null");
        }
        rateToBase = rateToBase.setScale(SCALE, RoundingMode.HALF_UP);
        if (rateToBase.signum() <= 0) {
            throw new IllegalArgumentException("Exchange rate must be positive (greater than zero), got " + rateToBase);
        }
    }

    /**
     * Factory that makes the "units of this currency per one unit of base" semantics explicit at
     * call sites.
     */
    public static ExchangeRate of(BigDecimal rateToBase, Currency baseCurrency) {
        return new ExchangeRate(rateToBase, baseCurrency);
    }
}
