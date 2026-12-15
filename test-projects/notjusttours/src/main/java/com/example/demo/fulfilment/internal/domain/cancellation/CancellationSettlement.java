package com.example.demo.fulfilment.internal.domain.cancellation;

import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import java.util.UUID;

/**
 * What a cancellation came to — everything the booking above needs to announce it, and nothing it would have
 * to reach back into the trip for.
 *
 * <p>Both sides in full, because a cancellation is two settlements at once and reporting one without the other
 * is how money goes missing: on each side, what is kept plus what goes back equals the whole.
 *
 * <p>Kind-agnostic: it used to name a {@code tripId} and an {@code excursionId} and lived in the excursion
 * package, which meant the transfer side would have needed a second copy of the same four figures under
 * different names. A cancellation settles the same way whatever was cancelled.
 */
public record CancellationSettlement(

        /** What was cancelled — a trip, a ride, or an excursion's pickup. */
        UUID serviceId,

        /** What it was a booking OF — the excursion, or the route. {@code null} where nothing names it. */
        UUID offeringId,

        /** The company that was to run it. */
        UUID supplierId,

        /** What the customer still pays after the cancellation — the fee. */
        Sales newSales,

        /** What goes back to the customer. */
        Sales refund,

        /** What the supplier is still owed despite the cancellation. */
        Cost supplierOwed,

        /** What the supplier releases. */
        Cost supplierReleased,

        /**
         * Whether the supplier already holds this booking and so has to be told it is off.
         *
         * <p>True from {@code SENT} onward, not just {@code INFORMED}: a request that left us is a request
         * they may already be acting on, and waiting for them to confirm receipt before telling them it is
         * cancelled is how a driver turns up for a trip nobody is taking. {@code DRAFT} never knew and
         * {@code DECLINED} already walked away — neither needs a word.
         *
         * <p>Read at the moment of cancelling, because it is a fact about what the supplier knew then. The
         * conversation moves on afterwards and the answer must not move with it.
         */
        boolean supplierAlreadyInformed) {
}
