package com.example.demo.credit.internal.application;

import com.example.demo.credit.internal.domain.PayoutRequest;
import com.example.demo.shared.domain.money.Money;
import java.util.List;
import java.util.UUID;

/**
 * The customer payout-request flow ({@code docs/actions.md}, "What changes if a refund becomes a request"):
 * asking takes a HOLD on refundable credit exactly as a checkout does, so the money cannot be spent while an
 * operator decides; approving settles the hold as {@code REFUND_OUT} against a verified payment refund;
 * rejecting or withdrawing releases it. The same two endings an order has.
 */
public interface PayoutRequests {

    /**
     * Open a request and hold the money. Refused whole when the customer's free REFUNDABLE credit in the
     * asked currency does not cover it — exact-or-refuse, goodwill never counts, no FX.
     */
    PayoutRequest request(UUID customerId, Money amount, String destination, String idempotencyKey);

    /** The customer takes an undecided ask back; the hold releases. */
    void withdraw(UUID customerId, UUID requestId);

    /**
     * The operator paid it: {@code payoutRef} must name a payment refund the payment module actually
     * recorded, agreeing with the request's amount — the record follows the money, never precedes it.
     */
    void approve(UUID requestId, String payoutRef, String note, UUID by);

    /** The operator said no; the hold releases and the money is spendable again. */
    void reject(UUID requestId, String note, UUID by);

    /** The customer's own asks, newest first. */
    List<PayoutRequest> listFor(UUID customerId);

    /** The operator's desk: {@code pendingOnly} = the inbox; otherwise the whole history, newest first. */
    List<PayoutRequest> desk(boolean pendingOnly);
}
