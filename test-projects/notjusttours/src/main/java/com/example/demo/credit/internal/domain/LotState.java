package com.example.demo.credit.internal.domain;

/**
 * Where one lot of credit stands.
 *
 * <p>A lot is a spendable unit. Spending part of one <strong>splits</strong> it: the lot becomes
 * {@code SUPERSEDED} and the untouched remainder is minted as a new lot, which the old one names as its
 * follower. So a lot is never partly spent — it is whole, superseded, or finished.
 *
 * <p>Holding does not split and does not change the state. An abandoned checkout must leave no debris behind,
 * and a hold that expired into nothing should not be visible in the chain a year later.
 */
public enum LotState {

    /** Spendable. May have holds standing against it, which are not part of the lot's own state. */
    OPEN,

    /**
     * Partly spent. The spend took its share and the rest lives in the follower this lot names.
     *
     * <p>Terminal for this row: a superseded lot is never spent again, never held again, and never expires.
     * Everything that happens next happens to its follower.
     */
    SUPERSEDED,

    /** Spent exactly, to the last unit. No follower — there was no remainder to carry. */
    SPENT,

    /** Goodwill that lapsed. Only ever reached from {@code OPEN}, and never by a cancellation refund. */
    EXPIRED,

    /** Paid back to the customer in money. Only ever reached by a lot whose source is refundable. */
    REFUNDED_OUT;

    /** Whether money can still be taken from this lot. */
    public boolean isSpendable() {
        return this == OPEN;
    }

    /** Whether this lot has finished its life — nothing further will happen to it. */
    public boolean isSettled() {
        return this != OPEN;
    }
}
