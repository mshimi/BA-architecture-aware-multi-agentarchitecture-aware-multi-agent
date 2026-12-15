package com.example.demo.cart.internal.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The discount math {@link PromoDiscount} owns: each eligible line's sales is discounted by the granted percentage
 * and rounded to the currency's fraction digits, then summed.
 */
class PromoDiscountTest {

    private static final UUID CODE = UUID.randomUUID();

    @Test
    void sumsThePerLineDiscountAtTheGrantedPercentage() {
        PromoDiscount discount = PromoDiscount.of(CODE, 25,
                List.of(new BigDecimal("100.00"), new BigDecimal("50.00")), Currency.EUR);

        // 25% of 100 = 25.00, of 50 = 12.50 → 37.50.
        assertThat(discount.total()).isEqualByComparingTo("37.50");
        assertThat(discount.percentage()).isEqualTo(25);
        assertThat(discount.promoCodeId()).isEqualTo(CODE);
    }

    @Test
    void roundsEachLineToTheCurrencyFractionDigits() {
        // 10% of 33.33 = 3.333 → 3.33 (HALF_UP to 2 digits).
        PromoDiscount discount = PromoDiscount.of(CODE, 10, List.of(new BigDecimal("33.33")), Currency.EUR);

        assertThat(discount.total()).isEqualByComparingTo("3.33");
    }

    @Test
    void noEligibleLinesIsAZeroDiscount() {
        PromoDiscount discount = PromoDiscount.of(CODE, 25, List.of(), Currency.EUR);

        assertThat(discount.total()).isEqualByComparingTo("0");
    }

    @Test
    void aCapTrimsTheDiscountToTheCeiling() {
        // 25% of 400 = 100, capped at 30.
        PromoDiscount discount = PromoDiscount.of(CODE, 25, List.of(new BigDecimal("400.00")), Currency.EUR,
                new BigDecimal("30.00"), Currency.EUR);

        assertThat(discount.total()).isEqualByComparingTo("30.00");
        // The percentage stays what was granted — the cap trims the money, it does not restate the offer.
        assertThat(discount.percentage()).isEqualTo(25);
    }

    @Test
    void aCapTheDiscountDoesNotReachChangesNothing() {
        PromoDiscount discount = PromoDiscount.of(CODE, 10, List.of(new BigDecimal("100.00")), Currency.EUR,
                new BigDecimal("50.00"), Currency.EUR);

        assertThat(discount.total()).isEqualByComparingTo("10.00");
    }

    @Test
    void theCapAppliesToTheWholeOrderRatherThanEachLine() {
        // Three lines of 100 at 25% = 75 total. A per-line cap of 30 would leave 75 untouched (25 < 30 each);
        // the order-level cap is what makes "up to €30 off" mean what it says.
        PromoDiscount discount = PromoDiscount.of(CODE, 25,
                List.of(new BigDecimal("100.00"), new BigDecimal("100.00"), new BigDecimal("100.00")),
                Currency.EUR, new BigDecimal("30.00"), Currency.EUR);

        assertThat(discount.total()).isEqualByComparingTo("30.00");
    }

    @Test
    void aCapInAnotherCurrencyIsIgnoredRatherThanConverted() {
        // The domain holds no FX rates. Trimming a real customer's discount by a made-up number would be worse
        // than honouring the uncapped percentage they were shown at checkout.
        PromoDiscount discount = PromoDiscount.of(CODE, 25, List.of(new BigDecimal("400.00")), Currency.EUR,
                new BigDecimal("30.00"), Currency.USD);

        assertThat(discount.total()).isEqualByComparingTo("100.00");
    }
}
