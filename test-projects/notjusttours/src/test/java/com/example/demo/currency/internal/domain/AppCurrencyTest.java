package com.example.demo.currency.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;

import com.example.demo.currency.CurrencyException;
import org.junit.jupiter.api.Test;

/**
 * Pure unit tests for the {@link AppCurrency} member entity. Lives in the same package as the
 * aggregate so the package-private mutators are reachable; state is asserted through the getters and
 * the typed {@link CurrencyException}s.
 */
class AppCurrencyTest {

    private static final ExchangeRate RATE = ExchangeRate.of(new BigDecimal("1.08"), Currency.EUR);

    @Test
    void registerCreatesInactiveNonBaseNonSalesWithoutRate() {
        AppCurrency usd = AppCurrency.register(Currency.USD);

        assertThat(usd.code()).isEqualTo(Currency.USD);
        assertThat(usd.isActive()).isFalse();
        assertThat(usd.isBase()).isFalse();
        assertThat(usd.isSales()).isFalse();
        assertThat(usd.exchangeRate()).isEmpty();
    }

    @Test
    void activateWithoutRateThrows() {
        AppCurrency usd = AppCurrency.register(Currency.USD);

        assertThatThrownBy(usd::activate)
                .isInstanceOf(CurrencyException.ExchangeRateRequired.class);
    }

    @Test
    void activateSucceedsOnceRateAssignedAndIsIdempotent() {
        AppCurrency usd = AppCurrency.register(Currency.USD);
        usd.assignExchangeRate(RATE);

        assertThat(usd.activate()).isTrue();
        assertThat(usd.isActive()).isTrue();
        assertThat(usd.activate()).isFalse(); // already active — no-op
    }

    @Test
    void deactivateBaseThrows() {
        AppCurrency eur = AppCurrency.register(Currency.EUR);
        eur.assignBase(null); // becomes base, active, rate 1-to-itself

        assertThatThrownBy(eur::deactivate)
                .isInstanceOf(CurrencyException.BaseCurrencyCannotBeDeactivated.class);
    }

    @Test
    void deactivateActiveNonBaseCurrency() {
        AppCurrency usd = AppCurrency.register(Currency.USD);
        usd.assignExchangeRate(RATE);
        usd.activate();

        assertThat(usd.deactivate()).isTrue();
        assertThat(usd.isActive()).isFalse();
    }

    @Test
    void deactivateAlsoDropsSales() {
        // sales ⇒ active: without the cascade the switcher would list a currency the resolver refuses.
        AppCurrency usd = AppCurrency.register(Currency.USD);
        usd.assignExchangeRate(RATE);
        usd.activate();
        usd.enableForSales();

        usd.deactivate();

        assertThat(usd.isActive()).isFalse();
        assertThat(usd.isSales()).isFalse();
    }

    @Test
    void enableForSalesRequiresActive() {
        AppCurrency usd = AppCurrency.register(Currency.USD);

        assertThatThrownBy(usd::enableForSales)
                .isInstanceOf(CurrencyException.CurrencyNotActive.class);
    }

    @Test
    void clearExchangeRateLeavesNoPathBackIntoSalesWithoutARate() {
        // clearExchangeRate deactivates (see below), and enableForSales requires active — so the old
        // "active but rateless" limbo is gone and re-entering sales demands a rate + activation again.
        AppCurrency usd = AppCurrency.register(Currency.USD);
        usd.assignExchangeRate(RATE);
        usd.activate();
        usd.clearExchangeRate();

        assertThat(usd.exchangeRate()).isEmpty();
        assertThatThrownBy(usd::enableForSales)
                .isInstanceOf(CurrencyException.CurrencyNotActive.class);
    }

    @Test
    void enableForSalesHappyPathAndIdempotent() {
        AppCurrency usd = AppCurrency.register(Currency.USD);
        usd.assignExchangeRate(RATE);
        usd.activate();

        assertThat(usd.enableForSales()).isTrue();
        assertThat(usd.isSales()).isTrue();
        assertThat(usd.enableForSales()).isFalse(); // already in sales — no-op
    }

    @Test
    void assignBaseBootstrapsFromInactiveRatelessState() {
        AppCurrency eur = AppCurrency.register(Currency.EUR);

        eur.assignBase(null);

        assertThat(eur.isBase()).isTrue();
        assertThat(eur.isActive()).isTrue();
        assertThat(eur.exchangeRate()).contains(ExchangeRate.of(BigDecimal.ONE, Currency.EUR));
    }

    @Test
    void assignBaseIsIdempotent() {
        AppCurrency eur = AppCurrency.register(Currency.EUR);
        eur.assignBase(null);

        assertThatCode(() -> eur.assignBase(Currency.USD)).doesNotThrowAnyException();
        assertThat(eur.isBase()).isTrue();
    }

    @Test
    void clearExchangeRateDropsRateSalesAndActive() {
        // A currency cannot be active without a rate (activate() enforces it), so losing the rate
        // must deactivate too — mirroring the Go reference's invalidateForRebase.
        AppCurrency usd = AppCurrency.register(Currency.USD);
        usd.assignExchangeRate(RATE);
        usd.activate();
        usd.enableForSales();
        assertThat(usd.isSales()).isTrue();

        assertThat(usd.clearExchangeRate()).isTrue();
        assertThat(usd.exchangeRate()).isEmpty();
        assertThat(usd.isSales()).isFalse();
        assertThat(usd.isActive()).isFalse();
        assertThat(usd.clearExchangeRate()).isFalse(); // nothing left to clear — no-op
    }

    @Test
    void rateUpdatedAtTracksAssignmentsButNotNoOps() {
        AppCurrency usd = AppCurrency.register(Currency.USD);
        assertThat(usd.rateUpdatedAt()).isEmpty();

        usd.assignExchangeRate(RATE);
        var stamped = usd.rateUpdatedAt().orElseThrow();

        usd.assignExchangeRate(RATE); // identical rate — no-op, no timestamp bump
        assertThat(usd.rateUpdatedAt()).contains(stamped);

        usd.clearExchangeRate();
        assertThat(usd.rateUpdatedAt()).isEmpty();
    }

    @Test
    void assignExchangeRateRejectsNull() {
        AppCurrency usd = AppCurrency.register(Currency.USD);

        assertThatThrownBy(() -> usd.assignExchangeRate(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void assignExchangeRateIsIdempotentForTheSameRate() {
        AppCurrency usd = AppCurrency.register(Currency.USD);

        assertThat(usd.assignExchangeRate(RATE)).isTrue();
        assertThat(usd.assignExchangeRate(RATE)).isFalse(); // unchanged — no-op
    }
}