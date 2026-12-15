package com.example.demo.currency.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.CurrencyView;
import com.example.demo.currency.internal.domain.AppCurrency;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only Spring Data repository for the currency query side. Separate from the command-side
 * {@code CurrencyJPARepository} (CQRS) and exposes only a projection into the {@link CurrencyView}
 * read model — no save / delete. Package-private: used only by {@link CurrencyQueriesHandler}.
 */
interface CurrencyReadRepository extends Repository<AppCurrency, Currency> {

    /**
     * Projects every currency straight into a {@link CurrencyView.Detail}, ordered by code. The
     * embedded {@code exchangeRate} components resolve to nulls when the currency has no rate.
     */
    @Query("select new com.example.demo.currency.CurrencyView$Detail("
            + "c.code, c.active, c.base, c.sales, "
            + "c.exchangeRate.rateToBase, c.exchangeRate.baseCurrency, c.rateUpdatedAt) "
            + "from AppCurrency c order by c.code")
    List<CurrencyView.Detail> findAllDetails();
}
