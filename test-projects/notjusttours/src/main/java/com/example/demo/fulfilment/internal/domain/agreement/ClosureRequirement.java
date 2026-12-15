package com.example.demo.fulfilment.internal.domain.agreement;

/**
 * A reason a booking is not ready to be closed.
 *
 * <p>Named rather than counted, because "no" is not a useful answer to an operator working a day's board. They
 * need to know which of the two sides is unfinished, on which service, so they can go and finish it — and on a
 * transfer booking with four rides, which of the four.
 */
public enum ClosureRequirement {

    /**
     * The customer still holds it. {@code CONFIRMED} is the one state that says something is still owed to
     * them; closing over it would file away a service that has not happened.
     */
    CUSTOMER_STILL_HOLDS,

    /**
     * The supplier never accepted it. Anything earlier than {@code ACCEPTED} means the conversation was left
     * unfinished, and a booking closed over a supplier who was only ever {@code SENT} to leaves nobody able to
     * say whether the service was actually run.
     *
     * <p>{@code DECLINED} counts too, deliberately: a declined service that nonetheless ran is a contradiction
     * somebody has to resolve before the booking is put away.
     */
    SUPPLIER_NOT_ACCEPTED,

    /**
     * No supplier is assigned to the service at all.
     *
     * <p>Distinct from {@link #SUPPLIER_NOT_ACCEPTED}, which is about how far the conversation has got. This
     * one is about whether there is anybody to have it with: a service can carry an accepted supplier state
     * and a null supplier id, because the two are separate fields.
     *
     * <p>It is checked here because closing is the handover to accounting, and what accounting does first is
     * work out who to pay. A cost owed to nobody is not a payable, it is a hole — and by the time anyone
     * notices, the reservation team has moved on and the person who knew is gone.
     */
    SUPPLIER_NOT_ASSIGNED
}
