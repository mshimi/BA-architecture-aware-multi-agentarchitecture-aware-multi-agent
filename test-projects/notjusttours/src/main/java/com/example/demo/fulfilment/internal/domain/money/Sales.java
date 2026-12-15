package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;

/**
 * What the customer pays — one currency, the gross figure, the net after payment fees, and that net restated
 * in EUR (what Stripe actually settles to the company account). The standing figure only; where a history is
 * kept ({@code Booking}), it is a separate list of {@link SalesChange}.
 *
 * <p>Default column names ({@code currency} / {@code sales} / {@code net_sales} / {@code net_sales_eur}) —
 * every embedding site overrides them with its own prefix.
 */
@Embeddable
public class Sales {

    /** The currency the customer was charged in. */
    @Enumerated(EnumType.STRING)
    @Column(name = "currency", length = 3)
    private Currency currency;

    /** What the customer pays. */
    @Column(name = "sales", precision = 19, scale = 4)
    private BigDecimal sales;

    /** What remains of it after the processor's cut. */
    @Column(name = "net_sales", precision = 19, scale = 4)
    private BigDecimal netSales;

    /**
     * {@link #netSales} restated in EUR at the processor's own settlement rate — what actually reaches the
     * company account for this figure. A recorded fact from the payment settlement, never computed from a
     * rate table here; {@code null} where none was recorded (EUR-settlement data absent, or the figure
     * predates the field).
     */
    @Column(name = "net_sales_eur", precision = 19, scale = 4)
    private BigDecimal netSalesEur;

    /**
     * The share of this figure a refund of {@code percent} returns — same currency, net left unset (the
     * processor's cut of a refund is the payment module's concern).
     */
    public Sales refundShare(int percent) {
        BigDecimal share = sales == null ? null
                : sales.multiply(BigDecimal.valueOf(percent))
                        .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
        return Sales.of(currency, share, null);
    }

    /**
     * A decided refund as a figure of this currency. An override arriving in another currency is refused —
     * there is no FX here; the refund settles what the customer was charged, in the currency they were
     * charged in.
     */
    public Sales decidedRefund(com.example.demo.shared.domain.money.Money decided) {
        return Sales.of(currency == null ? decided.currency() : currency, decided.amount(), null);
    }

    /** This figure as a {@link com.example.demo.shared.domain.money.Money} — {@code null} when it has no amount. */
    public com.example.demo.shared.domain.money.Money money() {
        return sales == null || currency == null ? null
                : com.example.demo.shared.domain.money.Money.of(sales, currency);
    }

    /** The net after the processor's cut — {@code null} where none was recorded; the read surface. */
    public BigDecimal netAmount() {
        return netSales;
    }

    /** The net in EUR as the processor settles it — {@code null} where none was recorded; the read surface. */
    public BigDecimal netAmountEur() {
        return netSalesEur;
    }

    /** An identical copy — so a history entry can hold this figure without sharing the embedded instance. */
    public Sales copy() {
        return Sales.of(currency, sales, netSales, netSalesEur);
    }

    /**
     * This figure less {@code other} — what remains charged once the refund side is taken out.
     *
     * <p>Refuses a figure in another currency rather than subtracting the bare amounts. Sales is what the
     * customer pays, so every part of a booking is held in the currency they were charged in and this never
     * fires in practice; it exists because when it did not, a ride priced in the supplier's currency had its
     * refund subtracted straight from a charge in the customer's, and the booking's total went far negative
     * without a word.
     */
    public Sales less(Sales other) {
        BigDecimal remainder = sales == null || other == null || other.sales == null ? sales
                : sales.subtract(other.sales);
        return Sales.of(currency, remainder, null);
    }

    /**
     * This figure with {@code delta} added — how the booking's total absorbs a change made to one service
     * beneath it. A negative delta lowers it.
     *
     * <p>The delta rather than the new value on purpose: a booking's total spans several services, so
     * substituting one service's new figure would silently drop the others.
     */
    public Sales movedBy(com.example.demo.shared.domain.money.Money delta) {
        BigDecimal moved = sales == null ? null : sales.add(delta.amount());
        return Sales.of(currency, moved, netSales, netSalesEur);
    }

    /** This figure restated as {@code amount} — the net is dropped, being a fact about the original charge. */
    public Sales at(com.example.demo.shared.domain.money.Money amount) {
        if (currency != null && amount.currency() != currency) {
            // The service was sold and paid for in one currency. Restating it in another is not an
            // adjustment — it is a data error, and letting it through moved the service's own figure while
            // the booking's total and its history silently stayed behind (a cross-currency delta is null).
            throw new IllegalArgumentException("sales were charged in " + currency + " and cannot be restated in "
                    + amount.currency());
        }
        return Sales.of(currency == null ? amount.currency() : currency, amount.amount(), null);
    }

    /** This figure less {@code amount}, in its own currency. */
    public Sales reducedBy(com.example.demo.shared.domain.money.Money amount) {
        BigDecimal remainder = sales == null ? null : sales.subtract(amount.amount());
        return Sales.of(currency, remainder, null);
    }

    public static Sales of(Currency currency, BigDecimal sales, BigDecimal netSales) {
        return of(currency, sales, netSales, null);
    }

    public static Sales of(Currency currency, BigDecimal sales, BigDecimal netSales, BigDecimal netSalesEur) {
        Sales figure = new Sales();
        figure.currency = currency;
        figure.sales = sales;
        figure.netSales = netSales;
        figure.netSalesEur = netSalesEur;
        return figure;
    }
}
