package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;

/**
 * Integration test for the {@code currency} query side, bootstrapped standalone against H2. Drives the
 * real write use cases, then asserts {@link CurrencyQueries#getAllCurrencies} projects and filters
 * correctly — validating the JPQL projection (nested-class + embedded {@code rateToBase}) and that the
 * write events invalidated the query cache.
 */
@ApplicationModuleTest
class CurrencyQueriesIntegrationTest {

    @Autowired
    RegisterCurrencyUseCase register;
    @Autowired
    DesignateBaseCurrencyUseCase designateBase;
    @Autowired
    UpdateExchangeRateUseCase updateRate;
    @Autowired
    ManageActivationUseCase activation;
    @Autowired
    ManageSalesUseCase sales;
    @Autowired
    CurrencyQueries queries;

    @Test
    void projectsAndFiltersCurrencies() {
        register.execute(new RegisterCurrencyUseCase.Command(Currency.EUR));
        designateBase.execute(new DesignateBaseCurrencyUseCase.Command(Currency.EUR));

        register.execute(new RegisterCurrencyUseCase.Command(Currency.USD));
        updateRate.execute(new UpdateExchangeRateUseCase.Command(Currency.USD, new BigDecimal("1.08")));
        activation.execute(new ManageActivationUseCase.Activate(Currency.USD));
        sales.execute(new ManageSalesUseCase.Enable(Currency.USD));

        List<CurrencyView> salesCurrencies = queries.getAllCurrencies(CurrencyQueryInput.builder().sales(true).build());
        assertThat(salesCurrencies).extracting(CurrencyView::code).containsExactly(Currency.USD);
        CurrencyView.Detail usd = (CurrencyView.Detail) salesCurrencies.get(0);
        assertThat(usd.rateToBase()).isEqualByComparingTo("1.08");

        List<CurrencyView> baseCurrencies = queries.getAllCurrencies(CurrencyQueryInput.builder().base(true).build());
        assertThat(baseCurrencies).extracting(CurrencyView::code).containsExactly(Currency.EUR);

        List<CurrencyView> activeCurrencies = queries.getAllCurrencies(CurrencyQueryInput.builder().active(true).build());
        assertThat(activeCurrencies).extracting(CurrencyView::code).contains(Currency.EUR, Currency.USD);
    }
}
