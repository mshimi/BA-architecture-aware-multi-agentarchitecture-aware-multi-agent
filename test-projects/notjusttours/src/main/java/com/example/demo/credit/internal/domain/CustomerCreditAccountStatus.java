package com.example.demo.credit.internal.domain;

/**
 * Whether the account's money may be touched right now.
 *
 * <p>Two values, and there is no third one waiting to be added. This carried {@code REFUND_REQUESTED} and
 * {@code REFUNDED} until nothing had ever set them: they came from the model the lot ledger replaced, where a
 * refund was a state the whole account passed through.
 *
 * <p>That is the wrong grain, which is why nothing could use them. A payout concerns <strong>one lot</strong> —
 * a customer with a €40 refundable lot and a €20 gift can cash out the first and keep spending the second — and
 * the lot already says {@link LotState#REFUNDED_OUT} when it has been paid. Freezing the whole account to pay
 * out a piece of it would stop the customer spending money nobody is refunding.
 *
 * <p>They were also quietly lying. {@code requireUsable} throws {@code AccountBlocked} for any status that is
 * not {@code USABLE}, so an account mid-refund would have told the customer it was blocked. With two values
 * that message is simply true.
 *
 * <p>If a customer-facing "ask for my money back" is built, it belongs here as neither. See
 * {@code docs/actions.md} — a payout request should place a <em>hold</em>, exactly as a checkout does, so the
 * money stops being spendable the moment it is claimed and only the claimed part is affected.
 */
public enum CustomerCreditAccountStatus {

    /** The ordinary state. Money may be granted, held, spent, released and paid out. */
    USABLE,

    /**
     * Frozen by an admin — nothing may be spent, held or cashed out, and the displayed balance reads as zero.
     *
     * <p>Says nothing about what is in the account: the lots are all still there and a freeze is reversible.
     * Money the customer is <em>owed</em> still lands while it stands — a freeze governs what they may do with
     * their money, never whether we admit owing it.
     */
    BLOCKED
}
