package com.example.demo.fulfilment.internal.domain.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * The one number a booking has to remember about how it was paid for, and the proportion it answers with.
 *
 * <p>These are the cases the reversal in the credit module stands on: get the share wrong and a refund lands
 * on the wrong kind of lot, which either hands the customer cash for a gift or refuses them cash that was
 * theirs.
 */
class CreditFundingTest {

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private static Money usd(String amount) {
        return Money.of(new BigDecimal(amount), Currency.USD);
    }

    @Test
    void aRefundCarriesTheSameProportionOfCreditTheBookingWasFundedAt() {
        CreditFunding funding = CreditFunding.of(eur("100.00"), eur("40.00"));

        assertThat(funding.shareOf(eur("100.00"))).isEqualTo(eur("40.00")); // the whole thing back
        assertThat(funding.shareOf(eur("50.00"))).isEqualTo(eur("20.00"));  // half of it
        assertThat(funding.shareOf(eur("25.00"))).isEqualTo(eur("10.00"));
    }

    @Test
    void partialRefundsNeedNoRunningTally() {
        // Three refunds of a third each carry a third of the credit each, and nothing has to remember what
        // has already gone back — which is the whole reason this is a ratio and not a decrementing balance.
        CreditFunding funding = CreditFunding.of(eur("90.00"), eur("30.00"));

        Money first = funding.shareOf(eur("30.00"));
        Money second = funding.shareOf(eur("30.00"));
        Money third = funding.shareOf(eur("30.00"));

        assertThat(first.add(second).add(third)).isEqualTo(eur("30.00"));
    }

    @Test
    void aRefundInAnotherCurrencyStillHasItsCreditPortion() {
        // A ride refunding in a currency other than the one charged is still 40% credit-funded. Freezing an
        // amount rather than a proportion would have needed an exchange rate here, in an entity, at a moment
        // that has nothing to do with rates.
        CreditFunding funding = CreditFunding.of(eur("100.00"), eur("40.00"));

        assertThat(funding.shareOf(usd("50.00"))).isEqualTo(usd("20.00"));
    }

    @Test
    void neverMoreThanIsOwed() {
        CreditFunding funding = CreditFunding.of(eur("100.00"), eur("100.00")); // wholly credit-funded

        assertThat(funding.shareOf(eur("30.00"))).isEqualTo(eur("30.00"));
    }

    @Test
    void aCardPaidBookingOwesNoCreditBack() {
        assertThat(CreditFunding.of(eur("100.00"), eur("0.00")).shareOf(eur("100.00"))).isEqualTo(eur("0.00"));
        assertThat(CreditFunding.of(eur("100.00"), null).any()).isFalse();
        assertThat(CreditFunding.none().shareOf(eur("100.00"))).isEqualTo(eur("0.00"));
    }

    @Test
    void aBookingChargedNothingHasNoProportionAtAll() {
        // Not "0% credit" — a question that was never asked. A zero denominator must not reach the division.
        CreditFunding funding = CreditFunding.of(eur("0.00"), eur("0.00"));

        assertThat(funding.any()).isFalse();
        assertThat(funding.shareOf(eur("10.00"))).isEqualTo(eur("0.00"));
    }

    @Test
    void creditInAnotherCurrencyThanTheChargeIsRefused() {
        // The settlement apportions in the payment currency, so this figure did not come from the settlement
        // and any proportion computed from it would be invented.
        assertThatThrownBy(() -> CreditFunding.of(eur("100.00"), usd("40.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("EUR");
    }
}
