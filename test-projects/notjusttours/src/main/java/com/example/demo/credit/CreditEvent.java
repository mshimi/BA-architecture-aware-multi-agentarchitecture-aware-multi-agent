package com.example.demo.credit;

import java.time.Instant;
import java.util.UUID;

/**
 * What the credit module tells the rest of the system — which, deliberately, is almost nothing.
 *
 * <p>The movement log is the durable record; routine credit traffic publishes no events. Two kinds of thing
 * leave the module: a call for a human (a situation the ledger has recorded correctly but cannot resolve on
 * its own, because either answer moves a customer's money on a judgment call), and — since 2026-09-06 — the
 * announcements of the <em>operator's own acts</em> (goodwill, cash-out, block, payout decision), published
 * for the {@code admin} module's audit trail. The rows still carry the full record ({@code acted_by},
 * {@code reason}); these are announcements, ids and display strings only.
 */
public sealed interface CreditEvent {

    /**
     * The ledger is right, and a person still has to decide.
     *
     * <p>{@code reason} is a short stable token, one per situation — {@code "paid-after-release"} (an order
     * was paid after its credit hold had been given back: the money may since have been spent elsewhere, and
     * neither re-taking nor forgiving it is this module's call) and {@code "untraceable-refund"} (a
     * cancellation's credit share could not be traced to the lots that funded it, so the residue was granted
     * as expiring goodwill rather than cashable money — a human may re-grant it refundable if tracing shows
     * it was the customer's own). {@code detail} is the sentence the operator reads.
     */
    record OperatorReviewNeeded(UUID customerId, UUID orderId, String reason, String detail, Instant at)
            implements CreditEvent {
    }

    /**
     * A customer asked for refundable credit back in money — the second call for a human, and the same
     * shape as the first: the ledger has already done its part (the amount is HELD, unspendable, exactly as
     * a checkout would hold it), and only an operator can decide to move real money. Consumed by
     * {@code adminnotification}; a request nobody sees is a request that sits forever on held funds.
     */
    record PayoutRequested(UUID requestId, UUID customerId, String amount, Instant at)
            implements CreditEvent {
    }

    // ── the operator's acts, announced for the audit trail ───────────────────────────────────

    /** An operator gave goodwill. Fired for operator grants only — system grants stay silent. */
    record CreditGranted(UUID customerId, String amount, String reason, UUID grantedBy, Instant at)
            implements CreditEvent {
    }

    /** An operator turned a refundable lot into money, against the verified payment refund {@code payoutRef}. */
    record CreditCashedOut(UUID customerId, UUID lotId, String amount, String payoutRef, UUID by, Instant at)
            implements CreditEvent {
    }

    /** An operator froze a customer's credit account. */
    record CreditAccountBlocked(UUID customerId, String reason, UUID by, Instant at) implements CreditEvent {
    }

    /** An operator lifted the freeze. */
    record CreditAccountUnblocked(UUID customerId, String reason, UUID by, Instant at) implements CreditEvent {
    }

    /** An operator answered a payout request — {@code approved} true settled it, false released the hold. */
    record PayoutRequestDecided(UUID requestId, UUID customerId, boolean approved, UUID by, Instant at)
            implements CreditEvent {
    }
}
