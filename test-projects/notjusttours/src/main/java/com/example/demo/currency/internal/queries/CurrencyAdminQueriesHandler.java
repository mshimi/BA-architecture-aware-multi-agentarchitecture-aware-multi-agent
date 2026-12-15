package com.example.demo.currency.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.CurrencyAdminQueries;
import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.annotations.Queries;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Read-side handler implementing {@link CurrencyAdminQueries} for the admin currency-management screen.
 *
 * <p>Reads the {@code currencies} table directly through {@link CurrencyReadRepository} on every call — no
 * cache, unlike {@link CurrencyQueriesHandler}. The admin must see exactly what is (and isn't) persisted,
 * with no lag after a registration or state change.
 */
@Queries
class CurrencyAdminQueriesHandler implements CurrencyAdminQueries {

    private final CurrencyReadRepository repository;

    CurrencyAdminQueriesHandler(CurrencyReadRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<CurrencyView.Detail> getAllInDb() {
        return List.copyOf(repository.findAllDetails());
    }

    @Override
    public List<Currency> getRegisterable() {
        Set<Currency> persisted = EnumSet.noneOf(Currency.class);
        repository.findAllDetails().forEach(detail -> persisted.add(detail.code()));

        List<Currency> registerable = new ArrayList<>();
        for (Currency code : Currency.values()) {
            if (!persisted.contains(code)) {
                registerable.add(code);
            }
        }
        return List.copyOf(registerable);
    }
}