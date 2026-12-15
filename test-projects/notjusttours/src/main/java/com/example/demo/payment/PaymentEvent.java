package com.example.demo.payment;

import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * The outcome of a payment, published by the payment module and consumed by booking's on-paid listener
 * ({@code @ApplicationModuleListener}). Small payloads (fit the serialized {@code event_publication} column).
 * The truth is the gateway's webhook, not the customer's browser redirect.
 */
public sealed interface PaymentEvent {

    UUID orderId();

    String sessionId();

    Instant occurredAt();

    /**
     * The session was paid. Carries the {@code fee} the gateway charged on the whole transaction (in the charge
     * currency) so the booking can record its net-of-fees sales — read from the charge's balance transaction,
     * falling back to a modelled estimate ({@code ProcessorFees}) when the read fails.
     */
    record Succeeded(UUID orderId, String sessionId, Money fee, Instant occurredAt) implements PaymentEvent {
        public Succeeded(UUID orderId, String sessionId, Money fee) {
            this(orderId, sessionId, fee, Instant.now());
        }
    }

    /** The session failed, expired or was cancelled. */
    record Failed(UUID orderId, String sessionId, String reason, Instant occurredAt) implements PaymentEvent {
        public Failed(UUID orderId, String sessionId, String reason) {
            this(orderId, sessionId, reason, Instant.now());
        }
    }

    /**
     * <strong>The customer's money moved but this system cannot account for it.</strong> The gateway reports the
     * session as paid while the local record says otherwise: it was already settled {@code CANCELLED} or
     * {@code FAILED} (typically the session was cancelled locally — by a supersede or the expiry sweep — while the
     * customer still had the embedded checkout mounted and went on to pay), or there is no local record for the
     * session at all.
     *
     * <p>Nothing can be fulfilled automatically from here: settling it would charge-and-fulfil outside the payment
     * window, and ignoring it is how the charge previously vanished without a trace. So this is an <em>ops alert</em>
     * — it is logged at ERROR and raised as an admin notification, and a human decides between refunding and
     * fulfilling manually.
     *
     * <p>{@code orderId} is best-effort: it is recovered from the Stripe session's {@code order_id} metadata when
     * there is no local transaction to read it from, and is {@code null} if that is missing too. {@code reason} is a
     * short stable token ({@code "cancelled-then-paid"}, {@code "no-local-record"}, {@code "dashboard-refund"} — a
     * refund made outside this system, so no booking ledger entry exists for it — or {@code "dispute"}), not a
     * message. {@code sessionId} degrades to a {@code "pi:<payment intent>"} marker when no local transaction
     * identifies the session.
     */
    record Unreconciled(UUID orderId, String sessionId, String reason, Instant occurredAt) implements PaymentEvent {
        public Unreconciled(UUID orderId, String sessionId, String reason) {
            this(orderId, sessionId, reason, Instant.now());
        }
    }

    /**
     * Money went back to the customer — a refund was actually made at the gateway (not merely computed).
     * <strong>Reacts:</strong> finance settles the {@code CLIENT_PAYABLE} raised by the adjustment that decided
     * this refund ({@code SettlementService.recordClientRefundPaid}).
     *
     * <p>{@code bookingReference} names the booking whose ledger it settles against — supplied by the admin who
     * ordered the refund, opaque to this module. {@code amount} is the charge-currency figure; {@code actualEur}
     * the EUR cash that left the bank (admin-entered, like every finance settlement). {@code refundRef} is the
     * command's stable key: finance deduplicates on it, so a redelivery settles nothing twice.
     */
    record Refunded(UUID orderId, String sessionId, String bookingReference, Money amount, Money actualEur,
            String refundRef, String reason, Instant occurredAt) implements PaymentEvent {
        public Refunded(UUID orderId, String sessionId, String bookingReference, Money amount, Money actualEur,
                String refundRef, String reason) {
            this(orderId, sessionId, bookingReference, amount, actualEur, refundRef, reason, Instant.now());
        }
    }
}
