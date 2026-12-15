package com.example.demo.credit.internal.domain;

/**
 * Where a lot of credit came from — and, because of that, everything about how it behaves.
 *
 * <p>This is the single fact that decides a lot's whole character. Nothing else about its nature is stored,
 * because two fields are two facts that can disagree, and a lot whose source says <em>gift</em> while some
 * other column says <em>refundable</em> is a bug nobody sees until a customer asks for their money.
 *
 * <table border="1">
 *   <caption>What each source implies</caption>
 *   <tr><th></th><th>{@code CANCELLATION_REFUND}</th><th>{@code GOODWILL}</th></tr>
 *   <tr><td>whose money</td><td>the customer's own, coming back</td><td>ours, given</td></tr>
 *   <tr><td>expires</td><td><strong>never</strong></td><td>yes</td></tr>
 *   <tr><td>can be cashed out</td><td>yes</td><td><strong>never</strong> — spendable only</td></tr>
 *   <tr><td>spent</td><td>last</td><td>first</td></tr>
 * </table>
 *
 * <p>The spend order falls out of the same two rules rather than being a policy of its own: goodwill is both
 * the money that lapses and the money that can never be reclaimed, so spending it first is right on both
 * counts. There is no version of this where the two pull in opposite directions.
 */
public enum GrantSource {

    /**
     * A booking was called off and what the customer paid came back as credit.
     *
     * <p>Their own money. It never expires — expiring it would be keeping money they paid us — and they may
     * ask for it in cash instead.
     */
    CANCELLATION_REFUND,

    /**
     * Given: an apology, a gesture, a promotion.
     *
     * <p>A gift, so it may be time-limited, and it can only ever be spent with us. There is no path by which
     * goodwill becomes cash in a customer's bank account; that would be buying back our own apology.
     */
    GOODWILL;

    /** Whether a lot from this source can be paid back to the customer in money. */
    public boolean refundable() {
        return this == CANCELLATION_REFUND;
    }

    /** Whether a lot from this source is given an expiry date when it is granted. */
    public boolean expires() {
        return this == GOODWILL;
    }
}
