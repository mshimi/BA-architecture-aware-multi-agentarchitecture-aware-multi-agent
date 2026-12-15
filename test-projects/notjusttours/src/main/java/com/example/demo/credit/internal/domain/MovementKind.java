package com.example.demo.credit.internal.domain;

/**
 * What one entry in the ledger records.
 *
 * <p>Every act against a lot writes exactly one movement, and movements are never edited or deleted. The lots
 * carry the current position; the movements are how it got there, and the only thing that can prove it.
 *
 * <p>Note which one splits. Only {@link #SPEND} does — a hold is a claim that may never be honoured, and an
 * abandoned checkout must leave no rows behind for somebody to puzzle over a year later.
 */
public enum MovementKind {

    /** A lot was born. */
    GRANT,

    /** A claim on an open lot for one order. Does not split it and does not change its state. */
    HOLD,

    /** A hold ended without being spent — the order died. The lot is untouched. */
    RELEASE,

    /** A hold became final. <strong>The only kind that splits a lot.</strong> */
    SPEND,

    /** A spend was undone; the money comes back as a new lot derived from the one that was spent. */
    REVERSAL,

    /** Goodwill lapsed. */
    EXPIRE,

    /** A refundable lot was paid back to the customer in money. */
    REFUND_OUT;

    /** Whether this kind takes money out of the customer's spendable balance. */
    public boolean reduces() {
        return this == HOLD || this == SPEND || this == EXPIRE || this == REFUND_OUT;
    }
}
