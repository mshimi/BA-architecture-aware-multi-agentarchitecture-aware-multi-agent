package com.example.demo.currency.internal.queries;

import com.example.demo.currency.CurrencyQueries;
import com.example.demo.currency.CurrencyQueryInput;
import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.domain.money.Currency;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-side handler implementing {@link CurrencyQueries}.
 *
 * <p>Currencies are reference data that changes rarely, so the full list is cached by {@link CurrencyDetailCache}
 * (Spring Cache / Caffeine) and each query just filters that cached list in memory — no database hit on the hot
 * path. The cache holds every currency (persisted rows merged over enum defaults) and is invalidated on any
 * change, synchronously after the write commits, by {@link CurrencyCacheEvictionListener} — so the next read
 * always reflects the latest currency state.
 */
@Queries
class CurrencyQueriesHandler implements CurrencyQueries {

    private final CurrencyDetailCache cache;

    CurrencyQueriesHandler(CurrencyDetailCache cache) {
        this.cache = cache;
    }

    @Override
    public List<CurrencyView> getAllCurrencies(CurrencyQueryInput input) {
        CurrencyQueryInput filter = input != null ? input : CurrencyQueryInput.builder().build();
        List<CurrencyView> result = new ArrayList<>();
        for (CurrencyView.Detail detail : cache.details()) {
            if ((filter.active() == null || detail.active() == filter.active())
                    && (filter.base() == null || detail.base() == filter.base())
                    && (filter.sales() == null || detail.sales() == filter.sales())) {
                result.add(detail);
            }
        }
        return List.copyOf(result);
    }

    @Override
    public Currency resolveSalesCurrency(String requestedCode) {
        List<CurrencyView.Detail> all = cache.details();
        Currency requested = parseCode(requestedCode);
        if (requested != null && isActiveSales(all, requested)) {
            return requested;
        }
        return defaultCurrency(all);
    }

    /** The ISO code as a {@link Currency}, or {@code null} when it is blank / not a supported code. */
    private static Currency parseCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        try {
            return Currency.fromCode(code.trim());
        } catch (IllegalArgumentException unknownCode) {
            return null;
        }
    }

    private static boolean isActiveSales(List<CurrencyView.Detail> all, Currency code) {
        return all.stream().anyMatch(d -> d.code() == code && d.active() && d.sales());
    }

    /** The default display currency: the base currency, else the first active sales currency, else {@code EUR}. */
    private static Currency defaultCurrency(List<CurrencyView.Detail> all) {
        Currency base = null;
        Currency firstSales = null;
        for (CurrencyView.Detail d : all) {
            if (d.base()) {
                base = d.code();
            }
            if (firstSales == null && d.active() && d.sales()) {
                firstSales = d.code();
            }
        }
        if (base != null) {
            return base;
        }
        return firstSales != null ? firstSales : Currency.EUR;
    }
}
