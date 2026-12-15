package com.example.demo.payment.internal;

import com.example.demo.payment.PaymentEvent;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.web.IntegrationIpCooldown;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Charge;
import com.stripe.model.Dispute;
import com.stripe.model.Event;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stripe's signed webhook ({@code POST /api/public/payments/stripe/webhook}). Public (under {@code /api/public/**})
 * and CSRF-exempt (for {@code /api/public/payments/**} in the security config) because it's server-to-server,
 * authenticated by Stripe's signature rather than a session. It verifies the signature, settles the
 * {@link PaymentTransaction} once (the idempotency guard makes redeliveries no-ops), and publishes the
 * {@link PaymentEvent} booking listens for. The raw request body is taken as a {@code String} so the signature
 * verifies against the exact bytes Stripe signed.
 *
 * <p><strong>Fail-closed:</strong> when {@code stripe.webhook-secret} is unset the handler rejects every delivery
 * with 503 rather than HMAC-verifying against an empty key (which would accept forged webhooks).
 */
@RestController
@RequestMapping("/api/public/payments/stripe")
class StripeWebhookController {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookController.class);

    private final PaymentTransactionRepository transactions;
    private final PaymentRefundRepository refunds;
    private final StripeSettlementReader settlementReader;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final String webhookSecret;

    StripeWebhookController(PaymentTransactionRepository transactions, PaymentRefundRepository refunds,
            StripeSettlementReader settlementReader, ApplicationEventPublisher events,
            PlatformTransactionManager txManager, @Value("${stripe.webhook-secret:}") String webhookSecret) {
        this.transactions = transactions;
        this.refunds = refunds;
        this.settlementReader = settlementReader;
        this.events = events;
        this.tx = new TransactionTemplate(txManager);
        this.webhookSecret = webhookSecret;
        if (webhookSecret == null || webhookSecret.isBlank()) {
            log.warn("stripe.webhook-secret is blank — the Stripe webhook is fail-closed and will reject all "
                    + "deliveries (503). Set STRIPE_WEBHOOK_SECRET to enable payment confirmations.");
        }
    }

    /**
     * Deliberately NOT {@code @Transactional} (F8): it used to be, which meant the Stripe settlement read
     * ran while a pool connection was held — with a read timeout longer than Stripe's ~10s delivery
     * patience, so one slow read produced a held connection, a redelivery, and a draining pool. Each
     * handler now wraps only its DATABASE work in a narrow {@link TransactionTemplate} block, and every
     * Stripe call happens outside any transaction.
     */
    @PostMapping("/webhook")
    ResponseEntity<String> webhook(@RequestBody(required = false) String payload,
            @RequestHeader(value = "Stripe-Signature", required = false) String signature,
            HttpServletRequest request) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            // Fail-closed: never verify against an empty key (that would accept forged webhooks).
            log.error("Rejected Stripe webhook — stripe.webhook-secret is not configured");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("webhook not configured");
        }

        payload = payload == null ? "" : payload;
        if (signature == null || signature.isBlank()) {
            return rejectSignature(request);
        }
        try {
            // The SDK's constructEvent parses JSON first. Verify credentials before parsing.
            Webhook.Signature.verifyHeader(payload, signature, webhookSecret, Webhook.DEFAULT_TOLERANCE);
        } catch (SignatureVerificationException | IllegalArgumentException | IndexOutOfBoundsException e) {
            return rejectSignature(request);
        }

        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, webhookSecret);
        } catch (SignatureVerificationException e) {
            return rejectSignature(request);
        }

        switch (event.getType()) {
            case "checkout.session.completed", "checkout.session.async_payment_succeeded" -> onPaid(event);
            case "checkout.session.expired" -> onFailed(event, "expired");
            case "checkout.session.async_payment_failed" -> onFailed(event, "async-payment-failed");
            // Second event: the balance transaction (the real fee / net) is attached to the charge — enrich the record.
            case "charge.updated" -> onChargeUpdated(event);
            // Money going BACK: the cumulative total mirrors onto the local record (every origin), and a refund
            // this system did not command — one made in the Stripe dashboard — raises the ops alert, because no
            // booking ledger entry exists for it and only a human can attribute it (F4, inbound half).
            case "charge.refunded" -> onChargeRefunded(event);
            case "refund.created" -> onRefundCreated(event);
            case "charge.dispute.created" -> onDisputeCreated(event);
            default -> { /* not a lifecycle event we act on — acknowledge and ignore */ }
        }
        return ResponseEntity.ok("ok");
    }

    private ResponseEntity<String> rejectSignature(HttpServletRequest request) {
        IntegrationIpCooldown.rejected(request);
        log.warn("Rejected Stripe webhook with an invalid signature");
        return ResponseEntity.badRequest().body("invalid signature");
    }

    private void onPaid(Event event) {
        session(event).ifPresent(session -> {
            if (!"paid".equals(session.getPaymentStatus())) {
                return; // an async method that hasn't cleared yet — wait for async_payment_succeeded
            }
            // A cheap pre-read decides the branch, so a redelivery costs neither a Stripe call nor a
            // transaction — and the settlement read below can happen with no connection held (F8).
            PaymentTransaction preRead = transactions.findBySessionId(session.getId()).orElse(null);
            if (preRead == null) {
                // Paid at Stripe with nothing to settle it against. Previously an invisible 200.
                tx.executeWithoutResult(status -> raiseUnreconciled(orderIdFromMetadata(session),
                        session.getId(), "no-local-record",
                        "Stripe reports session {} as paid but there is no local payment transaction for it"));
                return;
            }
            switch (preRead.status()) {
                case PENDING -> {
                    // The Stripe read, OUTSIDE any transaction and under the webhook's own short timeout.
                    StripeSettlement read = settlementReader.readSettlementForWebhook(session.getPaymentIntent());
                    tx.executeWithoutResult(status -> {
                        // Reload inside the transaction: the pre-read was untransacted and another delivery
                        // may have settled meanwhile (the @Version guard is the last line either way).
                        PaymentTransaction fresh = transactions.findBySessionId(session.getId()).orElse(null);
                        if (fresh == null || fresh.status() != PaymentTransaction.Status.PENDING) {
                            return;
                        }
                        StripeSettlement settlement = read;
                        Money fee = settlementReader.feeInChargeCurrency(settlement, fresh.chargedAmount());
                        if (settlement == null && session.getPaymentIntent() != null) {
                            // The read failed but the intent id was on the webhook all along — record at least
                            // that, or charge.updated can never find this row and the estimate is permanent (F2).
                            settlement = StripeSettlement.intentOnly(session.getPaymentIntent());
                        }
                        if (fresh.settleSucceeded(settlement)) {
                            events.publishEvent(new PaymentEvent.Succeeded(fresh.orderId(), fresh.sessionId(), fee));
                        }
                    });
                }
                // Already settled the same way — a Stripe redelivery. Idempotent no-op, and not worth a log line.
                case SUCCEEDED -> { }
                // The money moved anyway. Cancelling the local record does not stop a customer who still has the
                // embedded checkout mounted from paying, and expiring the session at Stripe is best-effort.
                case CANCELLED, FAILED -> tx.executeWithoutResult(status ->
                        raiseUnreconciled(preRead.orderId(), preRead.sessionId(), "cancelled-then-paid",
                                "Stripe reports session {} as paid but the local transaction is already terminal — "
                                        + "the customer was charged for an order that will not be fulfilled"));
            }
        });
    }

    /** Log at ERROR and publish the ops alert. See {@link PaymentEvent.Unreconciled}. */
    private void raiseUnreconciled(UUID orderId, String sessionId, String reason, String message) {
        log.error(message + " (order {}, reason {}) — needs ops review: refund or fulfil manually",
                sessionId, orderId, reason);
        events.publishEvent(new PaymentEvent.Unreconciled(orderId, sessionId, reason));
    }

    /**
     * The order id the gateway stamped on the session ({@code StripePaymentGateway#metadata}), used when there is no
     * local transaction to read it from. Null when the metadata is missing or unparseable — the alert is still worth
     * raising on the session id alone.
     */
    private static UUID orderIdFromMetadata(Session session) {
        try {
            Map<String, String> metadata = session.getMetadata();
            return metadata == null ? null : UUID.fromString(metadata.get("order_id"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Second event: enrich the settlement once Stripe attaches the charge's balance transaction (the real fee /
     * net), which — especially with async capture — is created a moment after the payment. Only the payment
     * {@link PaymentTransaction} audit record is updated; booking + finance already took the fee at confirmation
     * (event 1), where sync capture normally makes it available.
     *
     * <p><strong>Alternative not taken (kept as a note):</strong> publish a {@code PaymentEvent.FeeFinalized} here
     * so booking + finance <em>reconcile</em> their net-of-fees to the true fee (a ledger adjustment). Rejected for
     * now because it makes the accurate net depend on when {@code charge.updated} lands — if Stripe is slow to
     * attach the balance transaction, the booking's final net (and anything customer-facing derived from it) would
     * lag the confirmation and make the user wait longer. Revisit if exact reconciliation of the async edge case is
     * needed.
     */
    private void onChargeUpdated(Event event) {
        charge(event).ifPresent(charge -> {
            if (charge.getBalanceTransaction() == null || charge.getPaymentIntent() == null) {
                return; // balance transaction not attached yet — nothing new to record
            }
            boolean needsEnrichment = transactions.findBySettlementPaymentIntentId(charge.getPaymentIntent())
                    .map(found -> !found.hasSettlementFee())
                    .orElse(false);
            if (!needsEnrichment) {
                return; // unknown row, or already enriched — don't re-hit Stripe
            }
            // The Stripe read outside any transaction (F8), then a narrow one to record what it found.
            StripeSettlement settlement = settlementReader.readSettlementForWebhook(charge.getPaymentIntent());
            if (settlement == null || settlement.feeAmount() == null) {
                return;
            }
            tx.executeWithoutResult(status ->
                    transactions.findBySettlementPaymentIntentId(charge.getPaymentIntent()).ifPresent(fresh -> {
                        if (!fresh.hasSettlementFee()) {
                            fresh.recordSettlement(settlement);
                        }
                    }));
        });
    }

    private void onFailed(Event event, String reason) {
        session(event).ifPresent(session -> tx.executeWithoutResult(status ->
                transactions.findBySessionId(session.getId()).ifPresent(found -> {
                    if (found.settle(PaymentTransaction.Status.FAILED)) {
                        events.publishEvent(new PaymentEvent.Failed(found.orderId(), found.sessionId(), reason));
                    }
                })));
    }

    /**
     * Money went back on a charge — from ANY origin. The charge's cumulative {@code amount_refunded} is
     * mirrored onto the local record (SET, never added, so Stripe redeliveries and partial refunds are
     * naturally idempotent). Who ordered the refund does not matter here; origin handling lives on
     * {@code refund.created}, where the individual refund's metadata says whether this system commanded it.
     */
    private void onChargeRefunded(Event event) {
        charge(event).ifPresent(charge -> tx.executeWithoutResult(status ->
                findByIntentOrOrder(charge.getPaymentIntent(),
                        metadataOrderId(charge.getMetadata())).ifPresentOrElse(found -> {
                            BigDecimal total = toMajorUnits(charge.getAmountRefunded(), found.chargedAmount().currency());
                            found.recordRefundedTotal(total);
                            log.info("Recorded refunded total {} {} on session {} (order {})",
                                    total, found.chargedAmount().currency(), found.sessionId(), found.orderId());
                        }, () -> log.warn("charge.refunded for payment intent {} matches no local transaction — "
                                + "the refund is recorded at Stripe only", charge.getPaymentIntent()))));
    }

    /**
     * One individual refund came into being. A refund THIS system commanded carries the command's
     * {@code refund_ref} metadata (stamped by the admin refund endpoint) — its ledger settlement already
     * happened on the command's own {@code PaymentEvent.Refunded}, so the echo's one job is to CONFIRM the
     * durable {@link PaymentRefund} row: Stripe saying, with its own status, that the money actually moved.
     * A refund WITHOUT that stamp was made outside this system (the Stripe dashboard): no booking ledger
     * entry exists for it and only a human can attribute one, so it raises the
     * {@link PaymentEvent.Unreconciled} ops alert — previously it reached neither the payment records nor
     * finance, and revenue silently overstated.
     */
    private void onRefundCreated(Event event) {
        refund(event).ifPresent(refund -> {
            Map<String, String> metadata = refund.getMetadata();
            if (metadata != null && metadata.get("refund_ref") != null) {
                confirmOwnEcho(refund, metadata.get("refund_ref"));
                return; // the ledger settled on the command path — the echo only proves the money moved
            }
            PaymentTransaction tx = findByIntentOrOrder(refund.getPaymentIntent(), null).orElse(null);
            raiseUnreconciled(tx == null ? null : tx.orderId(),
                    tx == null ? "pi:" + refund.getPaymentIntent() : tx.sessionId(),
                    "dashboard-refund",
                    "Stripe refund " + refund.getId() + " was made outside this system on {} — no booking "
                            + "ledger entry exists for it");
            // Beside the alert, hand finance what CAN be attributed without a human: the order is known
            // from the transaction, so a Refunded goes out with the booking left blank — finance reflects
            // it where the order has exactly one revenue, and leaves the ambiguous case to the alert. The
            // "stripe:" refundRef namespace keeps it dedup-safe against commanded refunds and redeliveries.
            if (tx != null) {
                com.example.demo.shared.domain.money.Currency currency = tx.chargedAmount().currency();
                com.example.demo.shared.domain.money.Money amount =
                        com.example.demo.shared.domain.money.Money.of(
                                toMajorUnits(refund.getAmount(), currency), currency);
                // The dashboard refund gets its durable row too — recorded already CONFIRMED (Stripe made
                // it, Stripe is telling us about it) under the same "stripe:" namespace as the event, so a
                // later cash-out naming it verifies like any commanded refund. Idempotent on redelivery.
                if (refunds.findByRefundRef("stripe:" + refund.getId()).isEmpty()) {
                    refunds.save(PaymentRefund.external("stripe:" + refund.getId(), refund.getId(),
                            tx.sessionId(), tx.orderId(), amount,
                            currency == com.example.demo.shared.domain.money.Currency.EUR ? amount : null,
                            java.time.Instant.now()));
                }
                events.publishEvent(new PaymentEvent.Refunded(tx.orderId(), tx.sessionId(), null, amount,
                        currency == com.example.demo.shared.domain.money.Currency.EUR ? amount : null,
                        "stripe:" + refund.getId(), "dashboard-refund"));
            }
        });
    }

    /**
     * Our own command came back as Stripe's echo — mark its row {@code CONFIRMED}, finally reading the
     * {@code Refund}'s own status instead of discarding it. {@code failed}/{@code canceled} is left
     * {@code COMMANDED} and logged loudly: a cash-out verifying against it keeps seeing an unconfirmed
     * refund.
     */
    private void confirmOwnEcho(Refund refund, String refundRef) {
        refunds.findByRefundRef(refundRef).ifPresentOrElse(recorded -> {
            String status = refund.getStatus();
            if ("succeeded".equals(status) || "pending".equals(status)) {
                // pending is Stripe's normal in-flight state for bank-rail refunds — the command stands;
                // an eventual refund.failed arrives as its own event in the dashboard and stays visible there.
                recorded.confirm(refund.getId(), java.time.Instant.now());
            } else {
                log.warn("Stripe echoed refund {} (ref {}) with status {} — left unconfirmed",
                        refund.getId(), refundRef, status);
            }
        }, () -> log.warn("Stripe echoed refund {} with ref {} but no local refund row carries that ref — "
                + "commanded before refund rows existed, or by another environment", refund.getId(), refundRef));
    }

    /** A dispute opened against a charge — money may be pulled back. Starts as a visible ops alert. */
    private void onDisputeCreated(Event event) {
        dispute(event).ifPresent(dispute -> {
            PaymentTransaction tx = findByIntentOrOrder(dispute.getPaymentIntent(), null).orElse(null);
            raiseUnreconciled(tx == null ? null : tx.orderId(),
                    tx == null ? "pi:" + dispute.getPaymentIntent() : tx.sessionId(),
                    "dispute",
                    "Stripe dispute " + dispute.getId() + " opened against {} — respond in the dashboard");
        });
    }

    /**
     * The refund/dispute lookup: by the payment-intent id on the settlement (reliable for everything settled
     * since F2), falling back to the {@code order_id} metadata the gateway stamps on every payment intent —
     * which Stripe copies onto the charge — for rows settled before the id was recorded.
     */
    private Optional<PaymentTransaction> findByIntentOrOrder(String paymentIntentId, UUID orderId) {
        if (paymentIntentId != null) {
            Optional<PaymentTransaction> byIntent = transactions.findBySettlementPaymentIntentId(paymentIntentId);
            if (byIntent.isPresent()) {
                return byIntent;
            }
        }
        return orderId == null ? Optional.empty()
                : transactions.findFirstByOrderIdAndStatusOrderByCreatedAtDesc(orderId,
                        PaymentTransaction.Status.SUCCEEDED);
    }

    private static UUID metadataOrderId(Map<String, String> metadata) {
        try {
            return metadata == null ? null : UUID.fromString(metadata.get("order_id"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Stripe reports minor units; the local record keeps major units in the charge currency. */
    private static BigDecimal toMajorUnits(Long minorUnits, com.example.demo.shared.domain.money.Currency currency) {
        return minorUnits == null ? BigDecimal.ZERO
                : BigDecimal.valueOf(minorUnits).movePointLeft(currency.fractionDigits());
    }

    private Optional<Session> session(Event event) {
        // deserializeUnsafe (rather than the version-checked getObject) so a mismatch between the account's API
        // version and the SDK's pinned version can't silently drop a payment; the object shape we read is stable.
        try {
            if (event.getDataObjectDeserializer().deserializeUnsafe() instanceof Session session) {
                return Optional.of(session);
            }
        } catch (EventDataObjectDeserializationException e) {
            log.warn("Could not deserialize the checkout session from Stripe event {}: {}", event.getId(), e.getMessage());
        }
        return Optional.empty();
    }

    private Optional<Charge> charge(Event event) {
        try {
            if (event.getDataObjectDeserializer().deserializeUnsafe() instanceof Charge charge) {
                return Optional.of(charge);
            }
        } catch (EventDataObjectDeserializationException e) {
            log.warn("Could not deserialize the charge from Stripe event {}: {}", event.getId(), e.getMessage());
        }
        return Optional.empty();
    }

    private Optional<Refund> refund(Event event) {
        try {
            if (event.getDataObjectDeserializer().deserializeUnsafe() instanceof Refund refund) {
                return Optional.of(refund);
            }
        } catch (EventDataObjectDeserializationException e) {
            log.warn("Could not deserialize the refund from Stripe event {}: {}", event.getId(), e.getMessage());
        }
        return Optional.empty();
    }

    private Optional<Dispute> dispute(Event event) {
        try {
            if (event.getDataObjectDeserializer().deserializeUnsafe() instanceof Dispute dispute) {
                return Optional.of(dispute);
            }
        } catch (EventDataObjectDeserializationException e) {
            log.warn("Could not deserialize the dispute from Stripe event {}: {}", event.getId(), e.getMessage());
        }
        return Optional.empty();
    }
}
