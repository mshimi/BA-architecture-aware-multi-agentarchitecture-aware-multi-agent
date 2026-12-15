package com.example.demo.currency.internal.queries;

import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.domain.money.Currency;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * The cache boundary for the currency read side. {@link #details()} holds the full ordered list of every
 * {@link Currency} — the persisted row where one exists, an inactive / non-base / non-sales / no-rate default
 * where it does not — so a query never hits the database on the hot path and every currency is always present.
 * Currencies are admin-curated reference data that changes rarely, so caching the whole list maximises hit rate.
 *
 * <p>A separate bean from {@link CurrencyQueriesHandler} so the {@code @Cacheable} call crosses a proxy boundary
 * (self-invocation would bypass the cache aspect). Callers must treat the returned list as <strong>immutable</strong>.
 * Invalidated on any currency change by {@link CurrencyCacheEvictionListener}.
 */
@Component
class CurrencyDetailCache {

    private final CurrencyReadRepository repository;

    CurrencyDetailCache(CurrencyReadRepository repository) {
        this.repository = repository;
    }

    /**
     * Every currency — persisted rows merged over enum defaults, ordered by code. Cached until a currency changes,
     * so callers filter this list in memory rather than querying the database.
     */
    @Cacheable(CurrencyCaches.DETAILS)
    List<CurrencyView.Detail> details() {
        Map<Currency, CurrencyView.Detail> persisted = new EnumMap<>(Currency.class);
        for (CurrencyView.Detail detail : repository.findAllDetails()) {
            persisted.put(detail.code(), detail);
        }
        List<CurrencyView.Detail> all = new ArrayList<>(Currency.values().length);
        for (Currency code : Currency.values()) {
            all.add(persisted.getOrDefault(code, defaultFor(code)));
        }
        return List.copyOf(all);
    }

    /** The view for a currency with no persisted state yet: inactive, non-base, non-sales, no rate. */
    private static CurrencyView.Detail defaultFor(Currency code) {
        return new CurrencyView.Detail(code, false, false, false, null, null, null);
    }
}
