package com.example.demo.cart.internal.order.domain;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * The per-item split of a paid order into what each line contributed and netted — pure apportionment, no ports.
 * The order-level discount and the processor fee are spread across the lines by their share of the (charge-currency)
 * gross, so the per-line {@code sales} sum back to the order's charge total and the {@code netSales} to the amount
 * received after fees. Every figure stays in the charge currency; the supplier cost is intrinsic to each item and
 * is not part of this split.
 */
public record PaymentSettlement(List<Line> lines) {

    public PaymentSettlement {
        lines = List.copyOf(lines);
    }

    /** One item's outcome: {@code sales} paid and {@code netSales} received, both in the charge currency. */
    /**
     * One line's share of the settlement.
     *
     * @param sales what the customer was charged for it — gross less their promo discount. <strong>Not</strong>
     *              affected by how they paid: a booking's refund entitlement must not depend on whether the
     *              money came from a card or from store credit.
     * @param creditApplied how much of {@code sales} was paid with store credit rather than cash.
     * @param netSales {@code sales} less this line's share of the processor's fee.
     */
    public record Line(Money sales, Money creditApplied, Money netSales) {

        /** What actually arrived as money — the rest extinguished a liability we already carried. */
        public Money cashReceived() {
            return netSales.subtract(creditApplied);
        }
    }

    /**
     * Apportion {@code discountTotal} and {@code feeTotal} across {@code lineGross} (each line's gross in
     * {@code currency}) by gross share. A line's {@code sales} is its gross minus its share of the discount;
     * {@code netSales} is that minus its share of the fee. Both are floored at zero.
     *
     * <p><strong>Largest-remainder, not independent rounding.</strong> Rounding each line on its own drifts: three
     * equal lines sharing a 10.00 discount each lose 3.33 and the sales sum lands a cent below
     * {@code grossTotal − discount}, contradicting this type's "sums back to the charge total" contract and
     * intermittently failing any downstream reconciliation. So n−1 lines are rounded as before and the last line
     * takes the exact remainder — the cent lands somewhere real instead of evaporating.
     *
     * <p>The floor-at-zero rule wins over exactness when they conflict: a line whose share exceeds its gross is
     * clamped, and the remainder line is clamped too, so a pathological input cannot produce a negative figure.
     * Both totals are computed from the clamped values, so the invariant holds for every input that can round-trip.
     */
    /**
     * Split an order's money across its lines.
     *
     * <p><strong>{@code creditTotal} is new, and it matters more than it looks.</strong> Without it, an order
     * paid 40 by credit and 60 by card reported the same {@code sales} and {@code netSales} as one paid
     * entirely by card — so finance posted 98.20 as revenue received when 58.20 had arrived, and the other 40
     * had merely extinguished a liability already on the books. Every credit-funded booking was wrong, and
     * nothing downstream could tell.
     *
     * <p>It also made cancellation unanswerable. Cancel at 50% and the customer is owed 50; they paid 60 cash
     * and 40 credit. Whatever the right split is, the system could not express <em>any</em> of them.
     *
     * <p>{@code sales} and {@code netSales} keep their existing meanings on purpose — restating them would
     * silently change every finance posting ever made, and a refund entitlement must not depend on funding.
     */
    public static PaymentSettlement apportion(Currency currency, List<BigDecimal> lineGross,
            BigDecimal discountTotal, BigDecimal creditTotal, BigDecimal feeTotal) {
        BigDecimal grossTotal = lineGross.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = discountTotal == null ? BigDecimal.ZERO : discountTotal;
        BigDecimal credit = creditTotal == null ? BigDecimal.ZERO : creditTotal;
        BigDecimal fee = feeTotal == null ? BigDecimal.ZERO : feeTotal;

        // What the lines must add up to, in the currency's own scale.
        Money salesTotal = Money.of(grossTotal.subtract(discount).max(BigDecimal.ZERO), currency);
        Money netTotal = Money.of(salesTotal.amount().subtract(fee).max(BigDecimal.ZERO), currency);
        // Credit cannot exceed what was charged — a customer never pays more credit than the order came to.
        Money creditTotalMoney = Money.of(credit.min(salesTotal.amount()).max(BigDecimal.ZERO), currency);

        List<Line> lines = new ArrayList<>(lineGross.size());
        BigDecimal salesAssigned = BigDecimal.ZERO;
        BigDecimal netAssigned = BigDecimal.ZERO;
        BigDecimal creditAssigned = BigDecimal.ZERO;
        for (int i = 0; i < lineGross.size(); i++) {
            BigDecimal gross = lineGross.get(i);
            Money sales;
            Money netSales;
            Money creditApplied;
            if (i < lineGross.size() - 1) {
                BigDecimal share = grossTotal.signum() == 0 ? BigDecimal.ZERO
                        : gross.divide(grossTotal, 10, RoundingMode.HALF_UP);
                sales = Money.of(gross.subtract(discount.multiply(share)).max(BigDecimal.ZERO), currency);
                netSales = Money.of(sales.amount().subtract(fee.multiply(share)).max(BigDecimal.ZERO), currency);
                creditApplied = Money.of(creditTotalMoney.amount().multiply(share), currency);
            } else {
                // The last line absorbs the rounding remainder so the lines sum exactly to the totals.
                sales = Money.of(salesTotal.amount().subtract(salesAssigned).max(BigDecimal.ZERO), currency);
                netSales = Money.of(netTotal.amount().subtract(netAssigned).max(BigDecimal.ZERO), currency);
                creditApplied = Money.of(creditTotalMoney.amount().subtract(creditAssigned)
                        .max(BigDecimal.ZERO), currency);
            }
            salesAssigned = salesAssigned.add(sales.amount());
            netAssigned = netAssigned.add(netSales.amount());
            creditAssigned = creditAssigned.add(creditApplied.amount());
            lines.add(new Line(sales, creditApplied, netSales));
        }
        return new PaymentSettlement(lines);
    }
}
