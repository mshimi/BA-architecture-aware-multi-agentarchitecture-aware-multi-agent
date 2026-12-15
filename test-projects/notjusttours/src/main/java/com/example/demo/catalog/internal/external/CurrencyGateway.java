package com.example.demo.catalog.internal.external;

import com.example.demo.currency.CurrencyConverter;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code currency} module — the single place the catalog module converts a money
 * amount between currencies (storefront display currency, cross-currency sort keys). A thin pass-through over
 * {@link CurrencyConverter} with no DTO: kernel {@link BigDecimal}/{@link Currency} in and out. Exists so no catalog
 * class outside {@code internal/external} imports the {@code currency} module.
 */
@Component("catalogCurrencyGateway")
public class CurrencyGateway {

    // NOTE (currency Q1 / decision D5): this gateway intentionally exposes only the best-effort convert. Every
    // catalog call site is a *display* value — storefront prices and the EUR cross-currency sort key — where a
    // missing rate degrading to the unconverted amount beats failing the listing. Nothing in catalog charges money.
    // If a catalog path ever produces an amount that moves, add a convertStrict here rather than reusing this one.
    private final CurrencyConverter converter;

    CurrencyGateway(CurrencyConverter converter) {
        this.converter = converter;
    }

    /** The {@code amount} (in {@code from}) expressed in {@code to}; the amount unchanged when a rate is missing. */
    public BigDecimal convert(BigDecimal amount, Currency from, Currency to) {
        return converter.convert(amount, from, to);
    }
}
