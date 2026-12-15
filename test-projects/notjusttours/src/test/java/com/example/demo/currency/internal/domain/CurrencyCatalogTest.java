package com.example.demo.currency.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.example.demo.currency.CurrencyException;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the {@link CurrencyCatalog} aggregate root — focused on the orchestration and the
 * set-wide "exactly one base currency" invariant that is the reason the catalog exists.
 */
class CurrencyCatalogTest {

    private static CurrencyCatalog catalogWith(Currency... codes) {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        for (Currency code : codes) {
            catalog.register(code);
        }
        return catalog;
    }

    private static long currenciesWithRate(CurrencyCatalog catalog) {
        return catalog.members().stream().filter(m -> m.exchangeRate().isPresent()).count();
    }

    private static long baseCount(CurrencyCatalog catalog) {
        return catalog.members().stream().filter(AppCurrency::isBase).count();
    }

    @Test
    void emptyCatalogHasNoBase() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());

        assertThat(catalog.base()).isEmpty();
    }

    @Test
    void reconstituteRejectsMultipleBaseCurrencies() {
        AppCurrency eur = AppCurrency.register(Currency.EUR);
        eur.assignBase(null);
        AppCurrency usd = AppCurrency.register(Currency.USD);
        usd.assignBase(null);

        assertThatThrownBy(() -> CurrencyCatalog.reconstitute(List.of(eur, usd)))
                .isInstanceOf(CurrencyException.MultipleBaseCurrencies.class);
    }

    @Test
    void registerAddsMemberIdempotently() {
        CurrencyCatalog catalog = catalogWith(Currency.USD);

        assertThat(catalog.find(Currency.USD)).isPresent();
        catalog.register(Currency.USD); // already there — no-op
        assertThat(catalog.members()).hasSize(1);
    }

    @Test
    void designateFirstBaseActivatesAndMintsUnitRate() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR);

        catalog.designateBase(Currency.EUR);

        AppCurrency eur = catalog.find(Currency.EUR).orElseThrow();
        assertThat(eur.isBase()).isTrue();
        assertThat(eur.isActive()).isTrue();
        assertThat(eur.exchangeRate()).contains(ExchangeRate.of(BigDecimal.ONE, Currency.EUR));
        assertThat(catalog.base()).contains(eur);
    }

    @Test
    void designateBaseRejectsUnregisteredCurrency() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR);

        assertThatThrownBy(() -> catalog.designateBase(Currency.USD))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void designatingNewBaseDemotesPreviousKeepingExactlyOneBase() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR, Currency.USD);
        catalog.designateBase(Currency.EUR);
        catalog.setExchangeRate(Currency.USD, new BigDecimal("1.08"));
        catalog.activate(Currency.USD);

        catalog.designateBase(Currency.USD);

        assertThat(catalog.find(Currency.EUR).orElseThrow().isBase()).isFalse();
        assertThat(catalog.find(Currency.USD).orElseThrow().isBase()).isTrue();
        assertThat(baseCount(catalog)).isEqualTo(1);
    }

    @Test
    void designatingNewBaseWithoutReplacementRatesWipesAndDeactivatesTheRest() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR, Currency.USD, Currency.GBP);
        catalog.designateBase(Currency.EUR);

        catalog.setExchangeRate(Currency.USD, new BigDecimal("1.08"));
        catalog.activate(Currency.USD);
        catalog.enableForSales(Currency.USD);

        catalog.setExchangeRate(Currency.GBP, new BigDecimal("0.85"));
        catalog.activate(Currency.GBP);
        catalog.enableForSales(Currency.GBP);

        catalog.designateBase(Currency.USD);

        AppCurrency eur = catalog.find(Currency.EUR).orElseThrow();
        AppCurrency usd = catalog.find(Currency.USD).orElseThrow();
        AppCurrency gbp = catalog.find(Currency.GBP).orElseThrow();

        // new base: rate 1-to-itself, active, and keeps the sales state it already had
        assertThat(usd.isBase()).isTrue();
        assertThat(usd.exchangeRate()).contains(ExchangeRate.of(BigDecimal.ONE, Currency.USD));
        assertThat(usd.isActive()).isTrue();
        assertThat(usd.isSales()).isTrue();

        // everyone else: rate wiped, pulled out of sales AND deactivated (no rate ⇒ not active)
        assertThat(eur.exchangeRate()).isEmpty();
        assertThat(eur.isSales()).isFalse();
        assertThat(eur.isActive()).isFalse();
        assertThat(gbp.exchangeRate()).isEmpty();
        assertThat(gbp.isSales()).isFalse();
        assertThat(gbp.isActive()).isFalse();

        assertThat(currenciesWithRate(catalog)).isEqualTo(1);
    }

    @Test
    void designatingNewBaseWithReplacementRatesKeepsThoseMembersLive() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR, Currency.USD, Currency.GBP);
        catalog.designateBase(Currency.EUR);

        catalog.setExchangeRate(Currency.USD, new BigDecimal("1.08"));
        catalog.activate(Currency.USD);
        catalog.enableForSales(Currency.USD);

        catalog.setExchangeRate(Currency.GBP, new BigDecimal("0.85"));
        catalog.activate(Currency.GBP);
        catalog.enableForSales(Currency.GBP);

        // Re-base onto USD, handing GBP its new quote in the same operation; EUR gets none.
        catalog.designateBase(Currency.USD, Map.of(Currency.GBP, new BigDecimal("0.79")));

        AppCurrency eur = catalog.find(Currency.EUR).orElseThrow();
        AppCurrency gbp = catalog.find(Currency.GBP).orElseThrow();

        // GBP swapped straight onto the new quote — never rate-less, still active and in sales
        assertThat(gbp.exchangeRate()).contains(ExchangeRate.of(new BigDecimal("0.79"), Currency.USD));
        assertThat(gbp.isActive()).isTrue();
        assertThat(gbp.isSales()).isTrue();

        // EUR (the demoted base) had no replacement — wiped and deactivated
        assertThat(eur.isBase()).isFalse();
        assertThat(eur.exchangeRate()).isEmpty();
        assertThat(eur.isActive()).isFalse();

        assertThat(baseCount(catalog)).isEqualTo(1);
    }

    @Test
    void designateBaseRejectsAReplacementRateForTheNewBaseItself() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR, Currency.USD);
        catalog.designateBase(Currency.EUR);

        assertThatThrownBy(() -> catalog.designateBase(Currency.USD, Map.of(Currency.USD, BigDecimal.ONE)))
                .isInstanceOf(CurrencyException.BaseCurrencyRateIsFixed.class);
    }

    @Test
    void designateBaseRejectsAReplacementRateForAnUnregisteredCurrency() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR, Currency.USD);
        catalog.designateBase(Currency.EUR);

        assertThatThrownBy(() -> catalog.designateBase(Currency.USD, Map.of(Currency.GBP, BigDecimal.ONE)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void setExchangeRateBeforeBaseThrows() {
        CurrencyCatalog catalog = catalogWith(Currency.USD);

        assertThatThrownBy(() -> catalog.setExchangeRate(Currency.USD, BigDecimal.ONE))
                .isInstanceOf(CurrencyException.NoBaseCurrencyDesignated.class);
    }

    @Test
    void setExchangeRateOnBaseThrows() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR);
        catalog.designateBase(Currency.EUR);

        assertThatThrownBy(() -> catalog.setExchangeRate(Currency.EUR, BigDecimal.ONE))
                .isInstanceOf(CurrencyException.BaseCurrencyRateIsFixed.class);
    }

    @Test
    void setExchangeRateStoresRateAgainstCurrentBase() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR, Currency.USD);
        catalog.designateBase(Currency.EUR);

        catalog.setExchangeRate(Currency.USD, new BigDecimal("1.08"));

        assertThat(catalog.find(Currency.USD).orElseThrow().exchangeRate())
                .contains(ExchangeRate.of(new BigDecimal("1.08"), Currency.EUR));
    }

    @Test
    void deactivateBaseThrows() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR);
        catalog.designateBase(Currency.EUR);

        assertThatThrownBy(() -> catalog.deactivate(Currency.EUR))
                .isInstanceOf(CurrencyException.BaseCurrencyCannotBeDeactivated.class);
    }

    @Test
    void activateWithoutRateThrows() {
        CurrencyCatalog catalog = catalogWith(Currency.EUR, Currency.USD);
        catalog.designateBase(Currency.EUR);

        assertThatThrownBy(() -> catalog.activate(Currency.USD))
                .isInstanceOf(CurrencyException.ExchangeRateRequired.class);
    }
}