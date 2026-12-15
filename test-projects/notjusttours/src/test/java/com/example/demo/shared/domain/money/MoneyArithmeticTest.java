package com.example.demo.shared.domain.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Shared F1: the arithmetic that used to be hand-rolled on raw {@link BigDecimal} at 15+ call sites with divergent
 * rounding — hard-coded {@code setScale(2)}, {@code movePointLeft(2)}, ad-hoc division scales. The point of these
 * tests is the rounding policy (once, HALF_UP, at the currency's fraction digits) and the allocation invariant
 * (parts always sum back to the whole), because those are what the call sites got wrong.
 */
class MoneyArithmeticTest {

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private static Money sum(Money[] parts) {
        return Arrays.stream(parts).reduce(Money::add).orElseThrow();
    }

    @Test
    void multiplyByAQuantityRoundsOnceAtTheCurrency() {
        assertThat(eur("12.34").multiply(3)).isEqualTo(eur("37.02"));
        assertThat(eur("0.01").multiply(0)).isEqualTo(Money.zero(Currency.EUR));
        assertThat(eur("10.00").multiply(-2)).isEqualTo(eur("-20.00"));
    }

    @Test
    void multiplyByAFractionalFactorRoundsHalfUp() {
        // 10.00 × 1.005 = 10.05 exactly; 10.01 × 1.005 = 10.06005 → 10.06
        assertThat(eur("10.00").multiply(new BigDecimal("1.005"))).isEqualTo(eur("10.05"));
        assertThat(eur("10.01").multiply(new BigDecimal("1.005"))).isEqualTo(eur("10.06"));
        // the .005 boundary itself goes up, matching the constructor's documented HALF_UP
        assertThat(eur("1.00").multiply(new BigDecimal("0.125"))).isEqualTo(eur("0.13"));
    }

    @Test
    void percentageTakesAWholePercentageFigure() {
        assertThat(eur("200.00").percentage(15)).isEqualTo(eur("30.00"));
        assertThat(eur("10.00").percentage(new BigDecimal("2.9"))).isEqualTo(eur("0.29"));
        assertThat(eur("33.33").percentage(50)).isEqualTo(eur("16.67")); // 16.665 → HALF_UP
        assertThat(eur("100.00").percentage(0)).isEqualTo(Money.zero(Currency.EUR));
    }

    @Test
    void percentageMatchesTheMovePointLeftFormulaItReplaces() {
        // The catalog/booking call sites computed amount × percent ÷ 100 by hand; same answer, one policy.
        Money base = eur("87.65");
        for (int percent = 0; percent <= 100; percent++) {
            Money byHand = Money.of(base.amount().multiply(BigDecimal.valueOf(percent)).movePointLeft(2),
                    Currency.EUR);
            assertThat(base.percentage(percent)).as("%d%% of %s", percent, base).isEqualTo(byHand);
        }
    }

    @Test
    void divideRoundsAndSaysSoRatherThanThrowing() {
        // 10.00 / 3 is non-terminating: the old raw-BigDecimal sites had to pass a scale or blow up.
        assertThat(eur("10.00").divide(3)).isEqualTo(eur("3.33"));
        assertThat(eur("0.05").divide(2)).isEqualTo(eur("0.03")); // 0.025 → HALF_UP
        assertThatThrownBy(() -> eur("1.00").divide(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void divideDoesNotPromiseThePartsAddUp() {
        // Precisely why allocate exists: three thirds of 10.00 are 9.99.
        Money third = eur("10.00").divide(3);

        assertThat(third.add(third).add(third)).isEqualTo(eur("9.99")).isNotEqualTo(eur("10.00"));
    }

    @Test
    void allocateEquallyKeepsEveryMinorUnit() {
        Money[] thirds = eur("10.00").allocate(3);

        assertThat(thirds).containsExactly(eur("3.34"), eur("3.33"), eur("3.33"));
        assertThat(sum(thirds)).isEqualTo(eur("10.00"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "0.02", "10.00", "33.33", "99.99", "1234.56", "-10.00", "-0.01"})
    void anAllocationAlwaysSumsBackToTheWhole(String amount) {
        for (int parts = 1; parts <= 7; parts++) {
            assertThat(sum(eur(amount).allocate(parts)))
                    .as("%s over %d parts", amount, parts)
                    .isEqualTo(eur(amount));
        }
    }

    @Test
    void allocateByRatiosSplitsProportionallyAndStillSumsBack() {
        Money[] parts = eur("100.00").allocate(1, 2, 3);

        assertThat(parts).containsExactly(eur("16.67"), eur("33.33"), eur("50.00"));
        assertThat(sum(parts)).isEqualTo(eur("100.00"));
    }

    @Test
    void aZeroRatioGetsNothingAndCollectsNoStrayRemainder() {
        Money[] parts = eur("10.00").allocate(1, 0, 2);

        assertThat(parts[1]).isEqualTo(Money.zero(Currency.EUR));
        assertThat(sum(parts)).isEqualTo(eur("10.00"));
    }

    @Test
    void aNegativeAmountIsAllocatedInItsOwnDirection() {
        // A refund split three ways must not turn a cent into a charge.
        Money[] parts = eur("-10.00").allocate(3);

        assertThat(parts).allSatisfy(part -> assertThat(part.isPositive()).isFalse());
        assertThat(sum(parts)).isEqualTo(eur("-10.00"));
    }

    @Test
    void allocationRefusesNonsense() {
        assertThatThrownBy(() -> eur("10.00").allocate(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> eur("10.00").allocate(new int[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> eur("10.00").allocate(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> eur("10.00").allocate(1, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void arithmeticStillRefusesToMixCurrencies() {
        assertThatThrownBy(() -> eur("1.00").add(Money.of(BigDecimal.ONE, Currency.USD)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
