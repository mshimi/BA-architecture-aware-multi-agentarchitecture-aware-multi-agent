package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.shared.domain.money.Money;

/**
 * What an adjustment left behind — the new figures, and by how much each moved.
 *
 * <p><strong>The deltas are the point.</strong> The service holds its own sales and cost, but the booking above
 * holds the TOTALS across everything beneath it, and the totals cannot be recomputed from one service — a
 * transfer booking has several, each in its own currency. So the service reports what changed and the booking
 * applies that same change to its own figure. Handing back only the new values would leave the booking unable
 * to do anything with them.
 *
 * <p>A delta of zero is not the same as no delta: {@code null} means that side was not touched at all, which is
 * what stops a sales-only adjustment writing a spurious cost-history entry.
 */
public record AdjustmentOutcome(Sales sales, Cost cost, Money salesDelta, Money costDelta) {

    /** Whether the customer's side moved. */
    public boolean movedSales() {
        return salesDelta != null && !salesDelta.isZero();
    }

    /** Whether the supplier's side moved. */
    public boolean movedCost() {
        return costDelta != null && !costDelta.isZero();
    }
}
