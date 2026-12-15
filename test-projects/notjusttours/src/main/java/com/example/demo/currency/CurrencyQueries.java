package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import java.util.List;

/**
 * Query (read) side of the {@code currency} model — the CQRS counterpart to the
 * {@code CurrencyCatalogRepository} command port. Returns {@link CurrencyView} read models rather than
 * the write-side aggregate. An implementation lives under {@code internal/queries}.
 */
public interface CurrencyQueries {

    /**
     * Returns the currencies matching the given filter (by active / base / sales, or all).
     *
     * @param input the state filter — see {@link CurrencyQueryInput}
     */
    List<CurrencyView> getAllCurrencies(CurrencyQueryInput input);

    /**
     * Resolves a visitor's requested display currency to a usable one: the {@code requestedCode} (an ISO 4217 code,
     * e.g. {@code "USD"}) when it names an <strong>active sales</strong> currency, otherwise the
     * <strong>default</strong> (the base currency, or a fallback when none is set). Never {@code null} — the
     * storefront always has a currency to display in. A {@code null} / blank / unknown {@code requestedCode}
     * resolves to the default.
     */
    Currency resolveSalesCurrency(String requestedCode);
}
