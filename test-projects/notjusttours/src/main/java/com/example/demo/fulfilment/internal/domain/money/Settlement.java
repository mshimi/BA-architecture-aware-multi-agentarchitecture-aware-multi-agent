package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.shared.domain.money.Money;

/**
 * What calling something off comes to — on both sides at once.
 *
 * <p>Four figures, and the invariant that binds them: <strong>on each side, what is kept plus what goes back
 * equals the whole.</strong> Nothing is allowed to go missing between the customer's half and the supplier's.
 * That invariant is why this is one type and not two pairs of arguments — a caller cannot compute one side and
 * forget the other.
 *
 * <p><strong>The only place this arithmetic exists.</strong> It had been copied verbatim into three classes —
 * a trip's cancellation, a pickup's, and a no-show's — and the copies had already begun to drift: two of them
 * had a currency guard, the third did not. A fourth kind of sold thing would have made it four.
 *
 * <p>Takes figures and returns figures. It holds no entity, mutates nothing, and knows nothing about trips,
 * rides or bookings — which is what lets two unrelated classes both use it.
 */
public record Settlement(

        /** What the customer still pays — the cancellation fee. */
        Sales kept,

        /** What goes back to the customer. */
        Sales refunded,

        /** What the supplier is still owed despite the cancellation. */
        Cost owed,

        /** What the supplier releases. */
        Cost released) {

    /**
     * The frozen ladder decides.
     *
     * <p>{@code refundPercent} of the sales comes back and the rest is kept; the supplier is released in full,
     * because a service that will not run is not owed. Holding a supplier to a late cancellation is not a
     * variant of this method — it is arranged by changing the policy first, which is a separate, separately
     * audited act.
     *
     * <p>A zero percent — no tier still open, or no policy at all — means the fee is everything they paid.
     */
    public static Settlement byPolicy(Sales sales, Cost cost, int refundPercent) {
        Sales refunded = sales == null ? null : sales.refundShare(refundPercent);
        return new Settlement(
                sales == null ? null : sales.less(refunded),
                refunded,
                cost == null ? null : cost.zeroed(),
                cost == null ? null : cost.copy());
    }

    /**
     * A person decides — a no-show, a goodwill gesture, an operator's judgement.
     *
     * <p>Name one side and the other is what is left, on both halves. {@code null} means the default rather
     * than zero: no stated refund is "the customer keeps paying" (they had the seat held for them), and no
     * stated supplier charge is "the supplier is owed nothing".
     */
    public static Settlement decided(Sales sales, Cost cost, Money refundToCustomer, Money owedToSupplier) {
        Sales refunded = sales == null ? null
                : refundToCustomer == null ? sales.refundShare(0) : sales.decidedRefund(refundToCustomer);
        Cost owed = cost == null ? null
                : owedToSupplier == null ? cost.zeroed() : cost.decidedCharge(owedToSupplier);
        return new Settlement(
                sales == null ? null : sales.less(refunded),
                refunded,
                owed,
                cost == null ? null : cost.less(owed));
    }

    /**
     * The service <em>happened</em> and somebody decides the money anyway — a no-show, most of all.
     *
     * <p><strong>The supplier default is the exact opposite of {@link #decided}, and that is the whole reason
     * this is a separate method.</strong> A cancelled service will not run, so an unstated supplier figure
     * means they are owed nothing. A no-show service DID run — the seat was held, the car waited — so an
     * unstated figure means they are owed in full. The two defaults sat in two copies of this arithmetic for a
     * long time and nothing named the difference; folding them into one method would have silently picked one.
     *
     * <p>The customer side is the same on both: no stated refund means they keep paying.
     */
    public static Settlement afterDelivery(Sales sales, Cost cost, Money refundToCustomer,
            Money stillOwedToSupplier) {
        Sales refunded = sales == null ? null
                : refundToCustomer == null || refundToCustomer.isZero() ? sales.refundShare(0)
                        : sales.decidedRefund(refundToCustomer);
        Cost owed = cost == null ? null
                : stillOwedToSupplier == null ? cost.copy() : cost.decidedCharge(stillOwedToSupplier);
        return new Settlement(
                sales == null ? null : sales.less(refunded),
                refunded,
                owed,
                cost == null ? null : cost.less(owed));
    }

    /** What goes back, as a plain figure — {@code null} when there is no sales side at all. */
    public Money refundToCustomer() {
        return refunded == null ? null : refunded.money();
    }

    /** Whether the customer is actually owed something. A zero refund is announced to nobody. */
    public boolean returnsMoney() {
        Money refund = refundToCustomer();
        return refund != null && refund.isPositive();
    }
}
