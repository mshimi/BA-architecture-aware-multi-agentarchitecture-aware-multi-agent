package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;

/**
 * What a supplier is owed — kept in the supplier's own currency, which is not necessarily the customer's. The
 * standing figure only; where a history is kept ({@code Booking}), it is a separate list of {@link CostChange}.
 *
 * <p>Default column names ({@code currency} / {@code cost}) — every embedding site overrides them.
 */
@Embeddable
public class Cost {

    /** The supplier's currency. */
    @Enumerated(EnumType.STRING)
    @Column(name = "currency", length = 3)
    private Currency currency;

    /** What the supplier is owed. */
    @Column(name = "cost", precision = 19, scale = 4)
    private BigDecimal cost;

    /**
     * A decided supplier charge as a figure of this currency. An override arriving in another currency is
     * refused — there is no FX here; the charge settles what the supplier bills, in the currency they bill in.
     */
    public Cost decidedCharge(com.example.demo.shared.domain.money.Money decided) {
        return Cost.of(currency == null ? decided.currency() : currency, decided.amount());
    }

    /** This figure as a {@link com.example.demo.shared.domain.money.Money} — {@code null} when it has no amount. */
    public com.example.demo.shared.domain.money.Money money() {
        return cost == null || currency == null ? null
                : com.example.demo.shared.domain.money.Money.of(cost, currency);
    }

    /** This figure less {@code other} — what remains released once a decided charge is taken out. */
    public Cost less(Cost other) {
        BigDecimal remainder = cost == null || other == null || other.cost == null ? cost
                : cost.subtract(other.cost);
        return Cost.of(currency, remainder);
    }

    /** Zero in this figure's currency — the side of a cancellation on which nothing is owed. */
    public Cost zeroed() {
        return Cost.of(currency, BigDecimal.ZERO);
    }

    /** An identical copy — so a cancellation can hold this figure without sharing the embedded instance. */
    public Cost copy() {
        return Cost.of(currency, cost);
    }

    /**
     * This figure with {@code delta} added — how the booking's total absorbs a change made to one service
     * beneath it. A negative delta lowers it.
     *
     * <p>The delta rather than the new value on purpose: a booking's total spans several services, so
     * substituting one service's new figure would silently drop the others.
     */
    public Cost movedBy(com.example.demo.shared.domain.money.Money delta) {
        BigDecimal moved = cost == null ? null : cost.add(delta.amount());
        return Cost.of(currency, moved);
    }

    /** This figure restated as {@code amount}. */
    public Cost at(com.example.demo.shared.domain.money.Money amount) {
        return Cost.of(amount.currency(), amount.amount());
    }

    /** This figure less {@code amount}, in its own currency. */
    public Cost reducedBy(com.example.demo.shared.domain.money.Money amount) {
        BigDecimal remainder = cost == null ? null : cost.subtract(amount.amount());
        return Cost.of(currency, remainder);
    }

    public static Cost of(Currency currency, BigDecimal cost) {
        Cost figure = new Cost();
        figure.currency = currency;
        figure.cost = cost;
        return figure;
    }
}
