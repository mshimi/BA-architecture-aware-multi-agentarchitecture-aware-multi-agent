package com.example.demo.currency.internal.queries;

/**
 * Cache name(s) for the currency read side. A single cache holds the full ordered currency {@code Detail} list —
 * every {@link com.example.demo.shared.domain.money.Currency}, its persisted state merged over enum defaults —
 * which {@link CurrencyQueriesHandler} filters in memory. Populated by {@link CurrencyDetailCache}, invalidated on
 * any currency change by {@link CurrencyCacheEvictionListener}.
 */
final class CurrencyCaches {

    static final String DETAILS = "currency.details";

    private CurrencyCaches() {
    }
}
