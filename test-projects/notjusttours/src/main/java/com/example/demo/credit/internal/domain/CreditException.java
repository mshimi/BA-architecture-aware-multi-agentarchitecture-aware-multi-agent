package com.example.demo.credit.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * The ways moving credit can be refused.
 *
 * <p>Thrown, never returned. A ledger operation that cannot complete must take the transaction down with it —
 * a half-applied movement is worse than a failed one, and this codebase already carries a known defect where
 * a failure return commits partial mutations inside {@code @Transactional}.
 *
 * <p>Sealed, so the web layer's mapping to HTTP is checked by the compiler: a refusal added here stops the
 * build at the advice until somebody decides what the caller should be told.
 */
public abstract sealed class CreditException extends RuntimeException {

    protected CreditException(String message) {
        super(message);
    }

    /** The customer does not have this much to spend. Never clamped, never silently reduced. */
    public static final class InsufficientCredit extends CreditException {

        public InsufficientCredit(UUID customerId, Money asked, Money available) {
            super("customer " + customerId + " was asked for " + asked + " and has " + available);
        }
    }

    /** More was taken from a lot than it holds — an allocation bug, caught before it is written. */
    public static final class LotOverdrawn extends CreditException {

        public LotOverdrawn(UUID lotId, Money held, Money taken) {
            super("lot " + lotId + " holds " + held + " and " + taken + " was taken");
        }
    }

    /** The lot has already been spent, superseded, expired or paid out. Settled rows never reopen. */
    public static final class LotNotOpen extends CreditException {

        public LotNotOpen(UUID lotId, LotState state) {
            super("lot " + lotId + " is " + state + " — nothing further happens to it");
        }
    }

    /**
     * Goodwill cannot be paid back in money.
     *
     * <p>A gift is spendable with us and nothing else. Cashing it out would be buying back our own apology,
     * and the refusal belongs here — on the lot, where the source is — rather than in whichever screen asks.
     */
    public static final class NotRefundable extends CreditException {

        public NotRefundable(UUID lotId, GrantSource source) {
            super("lot " + lotId + " came from " + source + " — it can be spent but never refunded");
        }
    }

    /** A cancellation refund cannot be expired: it is the customer's own money coming back. */
    public static final class NotExpirable extends CreditException {

        public NotExpirable(UUID lotId, GrantSource source) {
            super("lot " + lotId + " came from " + source + " — the customer's own money does not lapse");
        }
    }

    /** A movement in one currency was applied to a lot in another. Credit never converts inside a lot. */
    public static final class CurrencyMismatch extends CreditException {

        public CurrencyMismatch(UUID lotId, Currency lot, Currency given) {
            super("lot " + lotId + " is in " + lot + " and was given " + given);
        }
    }

    /** A second hold was taken for one order. One order, one hold — reserving twice must not stack. */
    public static final class AlreadyHeld extends CreditException {

        public AlreadyHeld(UUID orderId) {
            super("order " + orderId + " already holds credit — reserving again would stack it");
        }
    }

    /** The account is frozen; no money moves in or out. */
    public static final class AccountBlocked extends CreditException {

        public AccountBlocked(UUID customerId) {
            super("the credit account of customer " + customerId + " is blocked");
        }
    }

    /**
     * The payout reference names no payment refund this system can see — or one that does not match.
     *
     * <p>A cash-out records that money went back to the customer; the record must follow the money, never
     * precede it. Before this check an operator could invent any reference, get a 200, and the lot read
     * "paid" with no cash having moved. The remedy is in the message: make the payment refund first, then
     * cash out naming the same reference.
     */
    public static final class PayoutNotVerified extends CreditException {

        public PayoutNotVerified(String payoutRef, String problem) {
            super("payout \"" + payoutRef + "\" cannot be verified: " + problem
                    + ". Make the payment refund first (admin → payments → refund), then cash out naming "
                    + "the same reference.");
        }
    }

    /**
     * The customer's refundable credit in the asked currency does not cover the request. Exact-or-refuse on
     * purpose: a partially-held payout ask would leave the customer guessing what they are actually getting,
     * and goodwill never counts — a gift is spendable with us and nothing else.
     */
    public static final class InsufficientRefundableCredit extends CreditException {

        public InsufficientRefundableCredit(com.example.demo.shared.domain.money.Money requested,
                com.example.demo.shared.domain.money.Money available) {
            super("only " + available + " of refundable credit is free in this currency — "
                    + requested + " was requested");
        }
    }

    /** No such payout request, or somebody else's — existence is not disclosed across customers. */
    public static final class PayoutRequestNotFound extends CreditException {

        public PayoutRequestNotFound(UUID requestId) {
            super("no payout request " + requestId);
        }
    }

    /** The request was already decided or withdrawn — terminal; a new ask is a new request. */
    public static final class PayoutRequestNotOpen extends CreditException {

        public PayoutRequestNotOpen(UUID requestId, String status) {
            super("payout request " + requestId + " is " + status + " — it can no longer change");
        }
    }
}
