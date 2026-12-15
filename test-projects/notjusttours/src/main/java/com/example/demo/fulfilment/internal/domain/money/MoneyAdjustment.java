package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * A change to what one sold thing is worth, as a value.
 *
 * <p>Four shapes, because the four are decided by different people for different reasons and flattening them
 * into "set the number" would lose why it moved. A renegotiated supplier rate is not a goodwill gesture, and an
 * audit that cannot tell them apart is not an audit.
 *
 * <p>Every case carries {@code reason}. That is not decoration: a figure that moved without a stated reason is
 * the one thing nobody can reconstruct later, and it is the first question asked when the month does not
 * balance.
 *
 * <p>Sealed, so a fifth kind of change makes the compiler visit everything that applies one.
 */
public sealed interface MoneyAdjustment {

    Instant at();

    UUID by();

    ActorRole role();

    /** Why — never optional. */
    String reason();

    /** What the customer pays becomes this. The supplier side is untouched. */
    record SetSales(Money to, Instant at, UUID by, ActorRole role, String reason) implements MoneyAdjustment {
    }

    /** What the supplier is owed becomes this — a renegotiated rate, a corrected quote. */
    record SetCost(Money to, Instant at, UUID by, ActorRole role, String reason) implements MoneyAdjustment {
    }

    /**
     * The supplier is owed {@code amount} less than they were — a service they partly failed to deliver.
     *
     * <p>Distinct from {@link SetCost} because it is a deduction from whatever the figure happens to be,
     * decided without needing to know it. An operator agreeing "knock fifty off" does not want to look the
     * current cost up first, and making them would be how the wrong figure gets typed.
     */
    record ReduceCost(Money amount, Instant at, UUID by, ActorRole role, String reason)
            implements MoneyAdjustment {
    }

    /**
     * The customer is charged {@code amount} less — a complaint settled, a promise not kept.
     *
     * <p>Reduces sales rather than raising a refund: this is what they should have been charged, and the
     * difference is settled by whatever pays it. A refund already made is a payment, not an adjustment.
     */
    record Compensate(Money amount, Instant at, UUID by, ActorRole role, String reason)
            implements MoneyAdjustment {
    }
}
