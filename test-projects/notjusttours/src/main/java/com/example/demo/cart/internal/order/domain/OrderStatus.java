package com.example.demo.cart.internal.order.domain;

/**
 * The lifecycle of an {@link Order}. An order is <em>valid</em> (holds its items, blocks a second order over
 * the same items) while {@link #CHECKOUT} (within its {@code validUntil}), {@link #AWAITING_PAYMENT} (within
 * its {@code payUntil}), or — on the ON-REQUEST branch — {@link #CONFIRMATION_REQUESTED} (within its
 * {@code answerUntil}) / {@link #CONFIRMED} (within its {@code confirmedUntil}); {@link #PAID} keeps the items
 * forever (they became bookings); the rest release them.
 *
 * <p>The non-terminal-holding set is what excludes an item from the cart — an item held by an
 * EXPIRED / SUPERSEDED / PAYMENT_FAILED / DECLINED order is back in the cart.
 */
public enum OrderStatus {
    /** Being assembled — promo, currency and booking fields are editable; validity = {@code validUntil}. */
    CHECKOUT,
    /**
     * ON-REQUEST: submitted to the supplier, awaiting their answer; validity = {@code answerUntil}. No money
     * moves in this state — no payment session exists yet.
     */
    CONFIRMATION_REQUESTED,
    /**
     * ON-REQUEST: the supplier said yes — the customer may now pay; validity = {@code confirmedUntil}.
     * {@code initiatePayment} enters from here exactly as it does from CHECKOUT.
     */
    CONFIRMED,
    /** Frozen, a payment session is live; validity = {@code payUntil}. */
    AWAITING_PAYMENT,
    /** Paid — bookings created, items purchased. Terminal. */
    PAID,
    /** ON-REQUEST: the supplier said no. Terminal — nothing was charged, items released. */
    DECLINED,
    /** ON-REQUEST: the customer withdrew their own request before paying. Terminal — nothing was charged. */
    CANCELLED,
    /** The payment session failed / was cancelled; the customer may start a new checkout. */
    PAYMENT_FAILED,
    /** Its validity window elapsed unpaid (or, on-request, unanswered / unpaid-after-yes). Items released. */
    EXPIRED,
    /** A newer checkout over one of its items displaced it. Items released. */
    SUPERSEDED;

    /** Whether an order in this status still holds its items (so they are hidden from the cart). */
    public boolean holdsItems() {
        return this == CHECKOUT || this == CONFIRMATION_REQUESTED || this == CONFIRMED
                || this == AWAITING_PAYMENT || this == PAID;
    }

    /** Whether an order in this status is still "live" for checkout (blocks a second order, subject to its clock). */
    public boolean isActive() {
        return this == CHECKOUT || this == CONFIRMATION_REQUESTED || this == CONFIRMED
                || this == AWAITING_PAYMENT;
    }
}
