package com.example.demo.cart.internal.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The per-item apportionment {@link PaymentSettlement} does when an order is paid: the discount and processor fee are
 * spread across the lines by gross share, so the per-line {@code sales} sum back to the charge total (gross −
 * discount) and the {@code netSales} to the amount received after the fee.
 */
class PaymentSettlementTest {

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    @Test
    void spreadsDiscountAndFeeAcrossLinesByGrossShare() {
        // gross 100 + 50 = 150; discount 30, fee 6.
        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR,
                List.of(new BigDecimal("100.00"), new BigDecimal("50.00")),
                new BigDecimal("30.00"), BigDecimal.ZERO, new BigDecimal("6.00"));

        // sales = gross − share·discount: 100−20=80, 50−10=40 (sum 120 = 150−30).
        assertThat(settlement.lines().get(0).sales()).isEqualTo(eur("80.00"));
        assertThat(settlement.lines().get(1).sales()).isEqualTo(eur("40.00"));
        // netSales = sales − share·fee: 80−4=76, 40−2=38 (sum 114 = 120−6).
        assertThat(settlement.lines().get(0).netSales()).isEqualTo(eur("76.00"));
        assertThat(settlement.lines().get(1).netSales()).isEqualTo(eur("38.00"));
    }

    @Test
    void perLineSalesAndNetSalesReconcileToTheOrderTotals() {
        List<BigDecimal> gross = List.of(new BigDecimal("100.00"), new BigDecimal("50.00"));
        BigDecimal discount = new BigDecimal("30.00");
        BigDecimal fee = new BigDecimal("6.00");

        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR, gross, discount,
                BigDecimal.ZERO, fee);

        Money salesSum = settlement.lines().stream().map(PaymentSettlement.Line::sales)
                .reduce(Money.zero(Currency.EUR), Money::add);
        Money netSum = settlement.lines().stream().map(PaymentSettlement.Line::netSales)
                .reduce(Money.zero(Currency.EUR), Money::add);

        assertThat(salesSum).isEqualTo(eur("120.00"));  // 150 gross − 30 discount
        assertThat(netSum).isEqualTo(eur("114.00"));    // 120 charge − 6 fee
    }

    @Test
    void aSingleItemTakesTheWholeDiscountAndFee() {
        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR,
                List.of(new BigDecimal("200.00")), new BigDecimal("30.00"), BigDecimal.ZERO,
                new BigDecimal("6.00"));

        assertThat(settlement.lines()).hasSize(1);
        assertThat(settlement.lines().get(0).sales()).isEqualTo(eur("170.00"));    // 200 − 30
        assertThat(settlement.lines().get(0).netSales()).isEqualTo(eur("164.00")); // 170 − 6
    }

    @Test
    void threeEqualLinesSharingAnIndivisibleDiscountStillSumBackExactly() {
        // D6: 10.00 over three equal lines is 3.333… each. Rounding every line independently gave 3 × 6.67 = 20.01
        // sales against a 20.00 charge total — a cent conjured out of rounding, and the type's "sums back" contract
        // broken. Largest-remainder puts the difference on the last line instead.
        List<BigDecimal> gross = List.of(new BigDecimal("10.00"), new BigDecimal("10.00"), new BigDecimal("10.00"));

        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR, gross,
                new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("1.00"));

        assertThat(settlement.lines().get(0).sales()).isEqualTo(eur("6.67"));
        assertThat(settlement.lines().get(1).sales()).isEqualTo(eur("6.67"));
        assertThat(settlement.lines().get(2).sales()).isEqualTo(eur("6.66")); // absorbs the remainder

        Money salesSum = settlement.lines().stream().map(PaymentSettlement.Line::sales)
                .reduce(Money.zero(Currency.EUR), Money::add);
        Money netSum = settlement.lines().stream().map(PaymentSettlement.Line::netSales)
                .reduce(Money.zero(Currency.EUR), Money::add);

        assertThat(salesSum).isEqualTo(eur("20.00")); // 30 gross − 10 discount, to the cent
        assertThat(netSum).isEqualTo(eur("19.00"));   // 20 charge − 1 fee, to the cent
    }

    @Test
    void creditIsSplitByGrossShareAndLeavesSalesAlone() {
        // The defect this figure exists for: gross 100 + 50, 60 of it paid with credit. Before, both lines
        // read exactly as if a card had paid for all of it, and finance posted 148.50 as money received when
        // 88.50 arrived.
        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR,
                List.of(new BigDecimal("100.00"), new BigDecimal("50.00")),
                BigDecimal.ZERO, new BigDecimal("60.00"), new BigDecimal("1.50"));

        assertThat(settlement.lines().get(0).creditApplied()).isEqualTo(eur("40.00"));
        assertThat(settlement.lines().get(1).creditApplied()).isEqualTo(eur("20.00"));
        // Sales are untouched by the funding — what a booking is worth cannot depend on how it was paid for.
        assertThat(settlement.lines().get(0).sales()).isEqualTo(eur("100.00"));
        assertThat(settlement.lines().get(1).sales()).isEqualTo(eur("50.00"));
        // What actually arrived: netSales less the part that was already ours to give.
        assertThat(settlement.lines().get(0).cashReceived()).isEqualTo(eur("59.00"));
        assertThat(settlement.lines().get(1).cashReceived()).isEqualTo(eur("29.50"));
    }

    @Test
    void anIndivisibleCreditShareStillSumsBackToWhatWasSpent() {
        // Same largest-remainder rule as the discount: three equal lines, 10.00 of credit, and the last line
        // absorbs. A credit split that summed to 10.01 would ask the ledger to take back a cent nobody spent.
        List<BigDecimal> gross = List.of(new BigDecimal("10.00"), new BigDecimal("10.00"), new BigDecimal("10.00"));

        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR, gross,
                BigDecimal.ZERO, new BigDecimal("10.00"), BigDecimal.ZERO);

        Money creditSum = settlement.lines().stream().map(PaymentSettlement.Line::creditApplied)
                .reduce(Money.zero(Currency.EUR), Money::add);

        assertThat(creditSum).isEqualTo(eur("10.00"));
        assertThat(settlement.lines().get(2).creditApplied()).isEqualTo(eur("3.34")); // absorbs the remainder
    }

    @Test
    void creditCannotExceedWhatWasCharged() {
        // A hold larger than the charge is upstream's bug, but it must not become a line claiming more credit
        // was spent than the order came to — the ledger would be asked to reverse money it never took.
        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR,
                List.of(new BigDecimal("100.00")), new BigDecimal("30.00"), new BigDecimal("200.00"),
                BigDecimal.ZERO);

        assertThat(settlement.lines().get(0).sales()).isEqualTo(eur("70.00"));
        assertThat(settlement.lines().get(0).creditApplied()).isEqualTo(eur("70.00"));
        assertThat(settlement.lines().get(0).cashReceived()).isEqualTo(eur("0.00"));
    }

    @Test
    void withoutADiscountOrFeeEachLineKeepsItsGross() {
        PaymentSettlement settlement = PaymentSettlement.apportion(Currency.EUR,
                List.of(new BigDecimal("100.00"), new BigDecimal("50.00")), null, null, BigDecimal.ZERO);

        assertThat(settlement.lines().get(0).sales()).isEqualTo(eur("100.00"));
        assertThat(settlement.lines().get(0).netSales()).isEqualTo(eur("100.00"));
        assertThat(settlement.lines().get(1).sales()).isEqualTo(eur("50.00"));
        assertThat(settlement.lines().get(1).netSales()).isEqualTo(eur("50.00"));
    }
}
