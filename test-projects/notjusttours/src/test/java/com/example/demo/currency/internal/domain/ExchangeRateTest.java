package com.example.demo.currency.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the {@link ExchangeRate} value object — its canonical-constructor invariants
 * (non-null, strictly positive), the {@code of} factory, and value equality.
 */
class ExchangeRateTest {

    @Test
    void storesRateAndBaseCurrency() {
        ExchangeRate rate = ExchangeRate.of(new BigDecimal("1.08"), Currency.EUR);

        assertThat(rate.rateToBase()).isEqualByComparingTo("1.08");
        assertThat(rate.baseCurrency()).isEqualTo(Currency.EUR);
    }

    @Test
    void acceptsUnitRate() {
        // the base currency's rate to itself
        ExchangeRate rate = ExchangeRate.of(BigDecimal.ONE, Currency.USD);

        assertThat(rate.rateToBase()).isEqualByComparingTo("1");
        assertThat(rate.baseCurrency()).isEqualTo(Currency.USD);
    }

    @Test
    void rejectsNullRate() {
        assertThatThrownBy(() -> ExchangeRate.of(null, Currency.EUR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be null");
    }

    @Test
    void rejectsNullBaseCurrency() {
        assertThatThrownBy(() -> ExchangeRate.of(BigDecimal.ONE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("base currency must not be null");
    }

    @Test
    void rejectsZeroRate() {
        assertThatThrownBy(() -> ExchangeRate.of(BigDecimal.ZERO, Currency.EUR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
    }

    @Test
    void rejectsNegativeRate() {
        assertThatThrownBy(() -> ExchangeRate.of(new BigDecimal("-0.5"), Currency.EUR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
    }

    @Test
    void normalizesToTheColumnScaleSoVoEventAndRowAlwaysAgree() {
        // The column is numeric(19,6); without normalization the event would carry the un-rounded
        // value while the database holds the rounded one.
        ExchangeRate rate = ExchangeRate.of(new BigDecimal("1.23456789"), Currency.EUR);

        assertThat(rate.rateToBase()).isEqualTo(new BigDecimal("1.234568")); // HALF_UP at scale 6
    }

    @Test
    void rejectsARateThatRoundsToZeroAtTheColumnScale() {
        // A positive rate below 0.0000005 would persist as 0.000000 and make the row unloadable
        // (the compact constructor rejects zero on the next Hibernate instantiation) — refuse it upfront.
        assertThatThrownBy(() -> ExchangeRate.of(new BigDecimal("0.0000004"), Currency.EUR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
    }

    @Test
    void factoryIsEquivalentToCanonicalConstructor() {
        ExchangeRate viaFactory = ExchangeRate.of(new BigDecimal("1.08"), Currency.EUR);
        ExchangeRate viaConstructor = new ExchangeRate(new BigDecimal("1.08"), Currency.EUR);

        assertThat(viaFactory).isEqualTo(viaConstructor);
    }

    @Test
    void equalsAndHashCodeAreValueBased() {
        ExchangeRate one = ExchangeRate.of(new BigDecimal("1.08"), Currency.EUR);
        ExchangeRate same = ExchangeRate.of(new BigDecimal("1.08"), Currency.EUR);
        ExchangeRate differentBase = ExchangeRate.of(new BigDecimal("1.08"), Currency.GBP);

        assertThat(one)
                .isEqualTo(same)
                .hasSameHashCodeAs(same)
                .isNotEqualTo(differentBase);
    }
}