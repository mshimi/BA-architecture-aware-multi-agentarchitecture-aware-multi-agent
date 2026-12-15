package com.example.demo.currency.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.example.demo.currency.CurrencyException;
import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit test for {@link ExchangeRateConverter}: converts through the base via {@code rateToBase}
 * ({@code amount × rateToBase(to) ÷ rateToBase(from)}), rounds to the target's fraction digits, and degrades
 * gracefully (same currency / null amount / missing rate → amount unchanged).
 */
@ExtendWith(MockitoExtension.class)
class ExchangeRateConverterTest {

    @Mock
    CurrencyDetailCache cache;

    /** A detail whose rate is quoted against {@code quotedAgainst} (the scenario's base, normally). */
    private static CurrencyView.Detail detail(Currency code, boolean base, String rate, Currency quotedAgainst) {
        return new CurrencyView.Detail(code, true, base, true,
                rate == null ? null : new BigDecimal(rate), rate == null ? null : quotedAgainst, null);
    }

    private ExchangeRateConverter converter() {
        return new ExchangeRateConverter(cache);
    }

    @Test
    void convertsThroughTheBase() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, "1", Currency.EUR),     // base
                detail(Currency.USD, false, "1.08", Currency.EUR), // 1 EUR = 1.08 USD
                detail(Currency.EGP, false, "65", Currency.EUR)));  // 1 EUR = 65 EGP

        // 10 EUR -> USD = 10 * 1.08 / 1
        assertThat(converter().convert(new BigDecimal("10"), Currency.EUR, Currency.USD)).isEqualByComparingTo("10.80");
        // 65 EGP -> EUR = 65 * 1 / 65
        assertThat(converter().convert(new BigDecimal("65"), Currency.EGP, Currency.EUR)).isEqualByComparingTo("1.00");
        // 100 EGP -> USD = 100 * 1.08 / 65 = 1.6615.. -> 1.66 (USD has 2 digits)
        assertThat(converter().convert(new BigDecimal("100"), Currency.EGP, Currency.USD)).isEqualByComparingTo("1.66");
    }

    @Test
    void sameCurrencyAndNullAreReturnedUnchanged() {
        assertThat(converter().convert(new BigDecimal("45.00"), Currency.EGP, Currency.EGP)).isEqualByComparingTo("45.00");
        assertThat(converter().convert(null, Currency.EUR, Currency.USD)).isNull();
    }

    @Test
    void aMissingRateReturnsTheAmountUnconverted() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, "1", Currency.EUR),
                detail(Currency.USD, false, null, null))); // USD has no rate

        assertThat(converter().convert(new BigDecimal("10"), Currency.EUR, Currency.USD)).isEqualByComparingTo("10");
    }

    @Test
    void aRateQuotedAgainstAnotherBaseCountsAsMissing() {
        // Mixed-base corruption (a rebase race, a manual DB edit): the USD rate still says "against GBP"
        // while EUR is base. Numbers from two rate regimes must never be combined — treat it as absent.
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, "1", Currency.EUR),
                detail(Currency.USD, false, "1.17", Currency.GBP)));

        assertThat(converter().convert(new BigDecimal("10"), Currency.EUR, Currency.USD)).isEqualByComparingTo("10");
        assertThatThrownBy(() -> converter().convertStrict(new BigDecimal("10"), Currency.EUR, Currency.USD))
                .isInstanceOf(CurrencyException.ExchangeRateRequired.class)
                .hasMessageContaining("USD");
    }

    @Test
    void strictConversionAgreesWithBestEffortWhenRatesExist() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, "1", Currency.EUR),
                detail(Currency.USD, false, "1.08", Currency.EUR),
                detail(Currency.EGP, false, "65", Currency.EUR)));

        assertThat(converter().convertStrict(new BigDecimal("100"), Currency.EGP, Currency.USD))
                .isEqualByComparingTo("1.66");
        assertThat(converter().convertStrict(new BigDecimal("45.00"), Currency.EGP, Currency.EGP))
                .isEqualByComparingTo("45.00");
        assertThat(converter().convertStrict(null, Currency.EUR, Currency.USD)).isNull();
    }

    @Test
    void strictConversionFailsInsteadOfSilentlyRelabellingTheAmount() {
        // The whole point of the strict variant: on a money-moving path, 5000 EGP must not become a 5000 USD charge.
        when(cache.details()).thenReturn(List.of(
                detail(Currency.USD, true, "1", Currency.USD),
                detail(Currency.EGP, false, null, null))); // EGP has no rate

        assertThatThrownBy(() -> converter().convertStrict(new BigDecimal("5000"), Currency.EGP, Currency.USD))
                .isInstanceOf(CurrencyException.ExchangeRateRequired.class)
                .hasMessageContaining("EGP"); // names the side that is missing a rate

        assertThatThrownBy(() -> converter().convertStrict(new BigDecimal("10"), Currency.USD, Currency.EGP))
                .isInstanceOf(CurrencyException.ExchangeRateRequired.class)
                .hasMessageContaining("EGP");
    }
}
