package com.example.demo.credit.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import java.util.Comparator;

/**
 * Which of a customer's lots is spent first.
 *
 * <p>One file, one comparator, so this is a decision rather than an accident. It was an accident before: the
 * grants were mapped {@code @OrderBy("grantedAt ASC")} and the loop took them in order, which made the system
 * FIFO because of a JPA annotation nobody had thought of as a policy.
 *
 * <p>The keys, and why each is where it is:
 *
 * <ol>
 *   <li><strong>Same currency as the checkout.</strong> Crossing currencies is the only step that invents a
 *       number — it costs a rate, two roundings, and the risk that no rate exists at all. Spending EUR lots on
 *       a EUR order needs none of that, so this key removes FX from the great majority of transactions.</li>
 *   <li><strong>Goodwill before the customer's own money.</strong> Goodwill expires and can never be cashed
 *       out; a cancellation refund does neither. Spending the cheaper money first protects the customer from
 *       watching a gift lapse while their own money sits untouched, and it retires the liability we can never
 *       be asked to pay in cash. These point the same way, which is why there is no tension here — under a
 *       model where refunds also expired, they would have pulled against each other.</li>
 *   <li><strong>Soonest to lapse.</strong> Within goodwill, spend what is about to be lost.</li>
 *   <li><strong>Oldest first.</strong> FIFO, demoted to a tie-break, which is what it always deserved to be.</li>
 *   <li><strong>By id.</strong> Two lots granted in the same millisecond must still order the same way on
 *       every run, or two replays of the reconciliation job disagree about which lot funded what.</li>
 * </ol>
 */
public final class AllocationPolicy {

    private AllocationPolicy() {
    }

    /** The order to spend lots in for a checkout settling in {@code checkoutCurrency}. */
    public static Comparator<CreditLot> forCheckout(Currency checkoutCurrency) {
        return Comparator
                .comparingInt((CreditLot lot) -> lot.currency() == checkoutCurrency ? 0 : 1)
                .thenComparingInt(lot -> lot.refundable() ? 1 : 0)
                .thenComparing(CreditLot::expiresAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(CreditLot::grantedAt)
                .thenComparing(CreditLot::id);
    }

    /**
     * The order to <em>refund</em> lots in — the reverse question, and deliberately not the same answer.
     *
     * <p>Only refundable lots can be paid out at all, and among them the oldest goes first so the customer is
     * given back the money they have been waiting on longest.
     */
    public static Comparator<CreditLot> forRefund() {
        return Comparator.comparing(CreditLot::grantedAt).thenComparing(CreditLot::id);
    }
}
