package com.example.demo.fulfilment.internal.domain.agreement;

/**
 * Whether the agreement exists at all.
 *
 * <p>The second of two axes, and deliberately separate from {@link BookingState.Status}. They answer
 * different questions and neither can stand in for the other:
 *
 * <pre>
 *   AgreementStatus   LIVE | CANCELLED           does this purchase still exist
 *   BookingState      OPEN | CLOSED | BLOCKED    how the work on it stands
 * </pre>
 *
 * <p>Squeezing cancellation into the other enum is what the module used to do, and it cost the distinction:
 * {@code CLOSED} and {@code CANCELLED} both meant "no more work here" while meaning opposite things about the
 * money. A closed booking ran and was paid for. A cancelled one was called off — refunded, its seats given
 * back, its customer told.
 *
 * <p><strong>The two axes move independently.</strong> Cancelling deliberately does not close the booking:
 * a called-off booking is usually where the work starts — a refund to pay out, a supplier to tell, a voucher
 * to withdraw — and closing it would say all of that was already done.
 *
 * <p>The cost is that {@code BookingState} alone no longer answers "is there anything to do here": a list
 * filtering on {@code OPEN} will surface cancelled bookings, which for a to-do queue is right and for a
 * "still to be delivered" list is not. Every such list has to say which of the two it means.
 */
public enum AgreementStatus {

    /** The purchase stands. Whatever happens to the work, the customer bought this and it is theirs. */
    LIVE,

    /**
     * Called off. Terminal — nothing brings an agreement back, and reopening the booking does not: a booking
     * that resumes after a cancellation is a new purchase, not this one waking up.
     */
    CANCELLED;

    /**
     * Whether the agreement may move from here to {@code to}.
     *
     * <p>One direction only, and no way back. Terminal used to be a sentence in the javadoc above and nothing
     * else — a rule anyone could break by assigning the field. Now it is the rule.
     */
    public boolean canMoveTo(AgreementStatus to) {
        return to == CANCELLED && this == LIVE;
    }
}
