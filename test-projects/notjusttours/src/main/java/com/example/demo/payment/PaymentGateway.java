package com.example.demo.payment;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The payment module's public port: create and cancel a checkout session for an order. Called by the booking
 * module (a port call, one-directional dependency {@code booking → payment}); the paid/failed outcome comes back
 * the other way as a {@link PaymentEvent}, so no cycle.
 */
public interface PaymentGateway {

    /** Open a checkout session for {@code request.orderId} charging {@code request.amount}. */
    Result<CheckoutSession, Failure> createCheckoutSession(Request request);

    /** Cancel a live session so a stale/abandoned checkout tab can no longer pay (idempotent). */
    void cancelSession(String sessionId);

    /**
     * The client secret of an already-open session, so the frontend can re-mount the embedded checkout without
     * opening a new session (e.g. the customer refreshed the payment step on an order already awaiting payment).
     * Empty when the session no longer exists or is no longer payable (expired / completed).
     */
    Optional<String> clientSecretFor(String sessionId);

    /**
     * Reconcile a stranded session directly against the provider — for the startup sweep that recovers payments that
     * completed but whose webhook was never received. Retrieves the session; if it is paid, settles the local
     * transaction record (idempotently) and returns {@link Paid} with the processor fee in the charge currency;
     * otherwise (unpaid, or the read failed) returns {@link NotPaid}. Never throws.
     */
    ReconcileResult reconcile(String sessionId);

    /**
     * The recorded settlement facts of a paid session, exactly as Stripe reported them — no FX is computed
     * here. {@code net} and {@code fee} are in the account's settlement currency (EUR); {@code exchangeRate}
     * is Stripe's presentment→settlement rate, {@code null} when the charge was already made in the settlement
     * currency. Empty when the session has no succeeded transaction or the post-payment settlement read failed
     * (later self-corrected by {@code charge.updated} — a caller snapshotting from this must tolerate absence).
     */
    Optional<Settlement> settlementFor(String sessionId);

    /**
     * What Stripe settles for one charge: net and fee in the settlement currency, the rate used, and the
     * transaction's identity as the dashboard shows it — the payment-intent id ({@code pi_…}) and the payment
     * method type ({@code card}, {@code paypal}, …), both {@code null} where the read did not capture them.
     */
    record Settlement(Money net, Money fee, BigDecimal exchangeRate, String paymentIntentId,
            String paymentMethod) {
    }

    /**
     * Refund {@code request.amount()} of a paid session's charge back to the customer — the missing last mile of
     * the refund chain: everything upstream (cancellation settlements, store credit) only computes figures, and
     * until now the cash move itself lived in the Stripe dashboard, invisible to the ledger.
     *
     * <p>Partial refunds are allowed (up to what was charged) and several may follow each other under distinct
     * {@code refundRef}s. Idempotent per {@code refundRef} — it keys the provider's idempotency guard, so a retried
     * command cannot move the money twice. On success a {@link PaymentEvent.Refunded} is published for finance
     * (ledger settlement) and any other watcher. Never throws; provider errors come back as
     * {@link RefundFailure#GATEWAY_ERROR}.
     */
    Result<RefundResult, RefundFailure> refund(RefundRequest request);

    /**
     * One refund command. {@code refundRef} is the caller's stable key for this decision (a complaint /
     * cancellation id) — reusing it replays, a new one refunds again. {@code bookingReference} names the booking
     * whose ledger the refund settles against ({@code payment} treats it as opaque); {@code actualEur} is the EUR
     * cash that leaves the bank, entered by the admin exactly like the finance settlement commands (equal to
     * {@code amount} for a EUR charge).
     */
    record RefundRequest(String sessionId, String bookingReference, Money amount, Money actualEur,
            String refundRef, String reason) {
    }

    /** The provider's confirmation: its refund id and what moved. */
    record RefundResult(String providerRefundId, Money amount) {
    }

    /**
     * The durable record of one refund, by the caller's {@code refundRef} — empty when no such refund was
     * ever made. This is the verification credit's cash-out runs before marking a lot paid out: a payout
     * reference that names no payment refund is a payout that never happened.
     */
    Optional<RefundRecord> refundFor(String refundRef);

    /**
     * One recorded refund. {@code confirmed} is Stripe's webhook echo saying the money actually moved —
     * a just-commanded refund is real but not yet confirmed; a caller deciding whether to trust it chooses
     * its own strictness. {@code actualEur} is the EUR cash that left the bank where the admin stated it.
     */
    record RefundRecord(String refundRef, UUID orderId, String bookingReference, Money amount,
            Money actualEur, boolean confirmed, Instant createdAt, Instant confirmedAt) {
    }

    /** Why a refund was not made. */
    enum RefundFailure {
        /** No paid transaction is recorded for the session — nothing to refund against. */
        NOT_REFUNDABLE,
        /** Non-positive, currency-mismatched, or exceeding what was charged. */
        INVALID_AMOUNT,
        GATEWAY_ERROR
    }

    /** The outcome of a {@link #reconcile(String)} check: paid (with the fee) or not. */
    sealed interface ReconcileResult permits Paid, NotPaid {
    }

    /** The session was paid at the provider; {@code fee} is the processor fee in the charge currency. */
    record Paid(Money fee) implements ReconcileResult {
    }

    /** The session was not paid, or its status could not be determined. */
    record NotPaid() implements ReconcileResult {
    }

    /**
     * What to charge and where to send the customer. {@code payUntil} is the order's hard deadline (the payment
     * window); {@code successUrl} is the page the customer returns to once payment completes. {@code lines} carries
     * the priced order lines so the gateway can surface them on the payment (metadata / description) — enriching
     * what shows in the provider dashboard beyond the bare {@code orderId}.
     */
    record Request(UUID orderId, String reference, Money amount, String customerEmail, Instant payUntil,
            String successUrl, String cancelUrl, List<Line> lines) {

        /** One priced line of the order shown in the gateway: an excursion by its {@code slug} (null for other services), and its cost. */
        public record Line(String excursionSlug, Money amount) {
        }
    }

    /**
     * The opened session: the gateway session id (stored as the order's payment reference) and the
     * {@code clientSecret} the frontend hands to Stripe's embedded checkout to render the on-site card form.
     */
    record CheckoutSession(String sessionId, String clientSecret) {
    }

    /** Why a session could not be opened. */
    enum Failure {
        INVALID_AMOUNT,
        GATEWAY_ERROR
    }
}
