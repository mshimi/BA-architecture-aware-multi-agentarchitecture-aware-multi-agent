package com.example.demo.cart;

import java.time.Instant;
import java.util.UUID;

/**
 * Order lifecycle events, raised by the cart module's {@code Order} aggregate. Id-only payloads so they fit
 * Modulith's serialized {@code event_publication} column. {@link Paid} is the module's outbound fulfilment
 * signal: the {@code booking} module listens for it and pulls the frozen {@link PaidOrder} snapshot back
 * through the {@link PaidOrders} port to mint bookings. The {@code payment} module never subscribes to these —
 * it is commanded via ports — so no module cycle forms.
 */
public sealed interface OrderEvent {

    UUID orderId();

    Instant occurredAt();

    /** A new checkout order was created. */
    record Created(UUID orderId, Instant occurredAt) implements OrderEvent {
        public Created(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /** A newer checkout displaced this order; {@code supersededByOrderId} is the replacement. */
    record Superseded(UUID orderId, UUID supersededByOrderId, Instant occurredAt) implements OrderEvent {
        public Superseded(UUID orderId, UUID supersededByOrderId) {
            this(orderId, supersededByOrderId, Instant.now());
        }
    }

    /** This order's validity window elapsed unpaid. */
    record Expired(UUID orderId, Instant occurredAt) implements OrderEvent {
        public Expired(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /** This order was paid — bookings should be created, cart items cleared, promo redeemed. */
    record Paid(UUID orderId, Instant occurredAt) implements OrderEvent {
        public Paid(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /**
     * The payment session failed or was cancelled; the customer may start a new checkout.
     *
     * <p>Added because {@code markPaymentFailed} announced nothing, which meant anything that had to be
     * undone on failure — releasing held store credit, most of all — could only be a call somebody remembered
     * to make. Every other terminal-negative transition already published; this was the gap.
     */
    record PaymentFailed(UUID orderId, Instant occurredAt) implements OrderEvent {
        public PaymentFailed(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /**
     * A payment succeeded at the gateway <em>after</em> this order's payment window closed, so it was refused: the
     * order stays unfulfilled and the customer is owed a refund. Terminal and permanent — the refusal is stamped on
     * the order so the startup reconciliation cannot later resurrect it (which would leave the customer with both
     * the refund and the bookings). {@code paymentSessionRef} is the gateway session id ops needs to find the charge.
     */
    record LatePaymentRefused(UUID orderId, String paymentSessionRef, Instant occurredAt) implements OrderEvent {
        public LatePaymentRefused(UUID orderId, String paymentSessionRef) {
            this(orderId, paymentSessionRef, Instant.now());
        }
    }

    // ── ON-REQUEST branch (docs/features/on-request-booking.md) ─────────────────────────────────────────
    // Id-only like every sibling; consumers pull the full snapshot back through the RequestedOrders port.

    /** The customer submitted an on-request order to the supplier — mail the supplier, notify ops. */
    record ConfirmationRequested(UUID orderId, Instant occurredAt) implements OrderEvent {
        public ConfirmationRequested(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /** The supplier (or admin on their behalf) accepted — the customer may pay now; mail the deep link. */
    record RequestAccepted(UUID orderId, Instant occurredAt) implements OrderEvent {
        public RequestAccepted(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /** The supplier declined — terminal, nothing charged; mail the apology. */
    record RequestDeclined(UUID orderId, Instant occurredAt) implements OrderEvent {
        public RequestDeclined(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /**
     * A submitted request is nearing its unanswered deadline (§6.5) — the reminder nudge, raised at most
     * once per request (the aggregate stamps {@code deadlineReminderSentAt} in the same transaction).
     * Ops re-pings the supplier; a request that expires unanswered expired on a customer who was promised
     * an answer.
     */
    record ConfirmationDeadlineApproaching(UUID orderId, Instant occurredAt) implements OrderEvent {
        public ConfirmationDeadlineApproaching(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /**
     * A CONFIRMED request lapsed unpaid — the supplier had said yes and deserves the stand-down note.
     * (An unanswered request that expires raises only {@link Expired}; nothing was ever committed.)
     */
    record RequestLapsed(UUID orderId, Instant occurredAt) implements OrderEvent {
        public RequestLapsed(UUID orderId) {
            this(orderId, Instant.now());
        }
    }

    /**
     * The customer withdrew their own request before paying — terminal, nothing charged; the supplier is
     * told no answer is needed (and to release capacity, if they had already said yes).
     */
    record RequestWithdrawn(UUID orderId, Instant occurredAt) implements OrderEvent {
        public RequestWithdrawn(UUID orderId) {
            this(orderId, Instant.now());
        }
    }
}
