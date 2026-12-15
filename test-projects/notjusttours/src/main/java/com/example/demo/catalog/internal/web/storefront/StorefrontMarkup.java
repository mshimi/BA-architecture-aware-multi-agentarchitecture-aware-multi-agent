package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Applies the platform markup percentage (from the {@code markup} module) to a storefront display amount. The
 * storefront reads are supplier <strong>NET</strong>; the markup is the platform's retail margin, layered on here so
 * a visitor sees the same retail price the cart will charge.
 *
 * <p>Rounds like the cart's {@code MarkedUpPrice}: the markup part is rounded {@code HALF_UP} to the currency's minor
 * units and then added — so the storefront "from"/calendar prices agree with the cart to the cent. Applied in the
 * amount's own cost currency, <em>before</em> any FX conversion (markup is a currency-independent percentage).
 */
public final class StorefrontMarkup {

    private StorefrontMarkup() {
    }

    /** {@code amount} plus {@code percentage}% (e.g. {@code 50} = +50%) in {@code currency}; unchanged if any input is null. */
    public static BigDecimal apply(BigDecimal amount, BigDecimal percentage, Currency currency) {
        if (amount == null || percentage == null || currency == null) {
            return amount;
        }
        BigDecimal markup = amount.multiply(percentage)
                .divide(BigDecimal.valueOf(100))
                .setScale(currency.fractionDigits(), RoundingMode.HALF_UP);
        return amount.add(markup);
    }
}