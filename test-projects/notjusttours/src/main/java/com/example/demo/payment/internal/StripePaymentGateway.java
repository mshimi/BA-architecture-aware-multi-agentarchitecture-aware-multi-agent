package com.example.demo.payment.internal;

import com.example.demo.payment.PaymentEvent;
import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The real {@link PaymentGateway}, backed by Stripe. {@code createCheckoutSession} opens an
 * <strong>embedded</strong> Checkout Session ({@code ui_mode=embedded}) — returning its {@code clientSecret} for
 * the frontend to render Stripe's on-site card form — and records a {@link PaymentTransaction} keyed by the Stripe
 * session id. Payment is confirmed asynchronously by {@link StripeWebhookController} (the signature-verified
 * webhook), which publishes the {@code PaymentEvent} booking listens for.
 *
 * <p>{@code Money} is major-unit {@link java.math.BigDecimal}; Stripe wants minor units, converted at this edge.
 * The create call carries a per-order idempotency key so a retried initiate can't open a second session.
 */
@Component
class StripePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);

    private final StripeClient stripe;
    private final PaymentTransactionRepository transactions;
    private final PaymentRefundRepository refunds;
    private final StripeSettlementReader settlementReader;
    private final ApplicationEventPublisher events;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    StripePaymentGateway(StripeClient stripe, PaymentTransactionRepository transactions,
            PaymentRefundRepository refunds, StripeSettlementReader settlementReader,
            ApplicationEventPublisher events,
            org.springframework.transaction.PlatformTransactionManager txManager) {
        this.stripe = stripe;
        this.transactions = transactions;
        this.refunds = refunds;
        this.settlementReader = settlementReader;
        this.events = events;
        this.tx = new org.springframework.transaction.support.TransactionTemplate(txManager);
    }

    @Override
    @Transactional
    public Result<CheckoutSession, Failure> createCheckoutSession(Request request) {
        Money amount = request.amount();
        if (amount == null || !amount.isPositive()) {
            return Result.failure(Failure.INVALID_AMOUNT);
        }
        // Normalize to the currency's minor unit first so an amount carrying excess scale (e.g. from an FX
        // conversion) can't throw an unhandled ArithmeticException from longValueExact() → a 500 to the customer.
        int fractionDigits = amount.currency().fractionDigits();
        long unitAmount = amount.amount()
                .setScale(fractionDigits, RoundingMode.HALF_UP)
                .movePointRight(fractionDigits)
                .longValueExact();

        // Capture synchronously so the charge's balance transaction (the real fee / net) exists when
        // checkout.session.completed fires (Stripe's default automatic_async leaves it null until moments later),
        // and carry a description + rich metadata so the dashboard shows the booking reference, totals and each
        // excursion line — not just the orderId.
        SessionCreateParams.PaymentIntentData.Builder paymentIntent = SessionCreateParams.PaymentIntentData.builder()
                .setCaptureMethod(SessionCreateParams.PaymentIntentData.CaptureMethod.AUTOMATIC)
                .setDescription("Booking " + request.reference());
        metadata(request).forEach(paymentIntent::putMetadata);

        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setUiMode(SessionCreateParams.UiMode.EMBEDDED_PAGE)
                // Embedded mode uses a single return_url (no success/cancel). Stripe substitutes the real id for
                // the {CHECKOUT_SESSION_ID} template when it sends the customer back to our return page. We omit
                // expires_at and let ExpireStaleOrdersJob cancel the session at payUntil.
                .setReturnUrl(request.successUrl() + "&session_id={CHECKOUT_SESSION_ID}")
                .setCustomerEmail(request.customerEmail())
                .setClientReferenceId(request.reference())
                .putMetadata("orderId", request.orderId().toString())
                .putMetadata("reference", request.reference())
                .addPaymentMethodType(SessionCreateParams.PaymentMethodType.CARD)
                .addPaymentMethodType(SessionCreateParams.PaymentMethodType.KLARNA)
                .addPaymentMethodType(SessionCreateParams.PaymentMethodType.PAYPAL)
                // No expires_at, exactly as the return_url comment above promises: the sweep cancels the
                // session at payUntil. Setting it to now+30min here (as this once did) poisons the
                // idempotency design — the timestamp differs on every attempt, so any RETRY of the same
                // order+amount became "same key, different params" and Stripe answered idempotency_error
                // until the key expired: a GATEWAY_ERROR loop on a perfectly payable order.
                .setPaymentIntentData(paymentIntent.setStatementDescriptor("BOOKING-" + request.reference()).build())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(amount.currency().code().toLowerCase(Locale.ROOT))
                                .setUnitAmount(unitAmount)
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("Booking " + request.reference())
                                        .build())
                                .build())
                        .build())
                .build();
        // The amount rides in the key on purpose (F3). A bare per-order key is stable for Stripe's ~24h
        // idempotency window — so when a first create succeeded at Stripe but rolled back locally, and the
        // customer then EDITED the order, the retry sent the same key with different params and Stripe
        // answered idempotency_error until the key expired: an unpayable order for a day. With the amount
        // in the key, an identical retry still dedupes and a changed order simply gets a fresh key.
        String baseKey = "checkout-session:" + request.orderId() + ":" + unitAmount;
        try {
            // A refused freeze cancels its session (so does the payUntil sweep), but Stripe's idempotency
            // cache keeps replaying the ORIGINAL create response — a dead session the customer can never pay,
            // whose re-saved id would even collide with the transaction table's unique session_id. A replay is
            // detected locally (a genuinely fresh create can't return an id we already recorded); the recovery
            // key appends the dead session's id, so an identical retry still dedupes onto the same recovery
            // session, and a recovery session that dies too just moves the key one hop further.
            String key = baseKey;
            for (int attempt = 0; attempt < 4; attempt++) {
                Session session = stripe.checkout().sessions().create(params,
                        RequestOptions.builder().setIdempotencyKey(key).build());
                PaymentTransaction replayed = transactions.findBySessionId(session.getId()).orElse(null);
                if (replayed == null) {
                    transactions.save(PaymentTransaction.open(session.getId(), request.orderId(),
                            amount.amount(), amount.currency().name()));
                    return Result.success(new CheckoutSession(session.getId(), session.getClientSecret()));
                }
                if (replayed.status() == PaymentTransaction.Status.PENDING) {
                    // The replayed session is still live and already recorded — hand it back as-is.
                    return Result.success(new CheckoutSession(session.getId(), session.getClientSecret()));
                }
                key = baseKey + ":after-" + session.getId();
            }
            log.warn("Stripe checkout session replay chain did not converge for order {}", request.orderId());
            return Result.failure(Failure.GATEWAY_ERROR);
        } catch (StripeException e) {
            log.warn("Stripe checkout session creation failed for order {}: {}", request.orderId(), e.getMessage());
            return Result.failure(Failure.GATEWAY_ERROR);
        }
    }

    @Override
    public Optional<String> clientSecretFor(String sessionId) {
        try {
            Session session = stripe.checkout().sessions().retrieve(sessionId);
            if ("open".equals(session.getStatus()) && session.getClientSecret() != null) {
                return Optional.of(session.getClientSecret());
            }
        } catch (StripeException e) {
            log.debug("Could not retrieve Stripe session {} to re-mount: {}", sessionId, e.getMessage());
        }
        return Optional.empty();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Deliberately NOT {@code @Transactional} (F8): both Stripe reads — the session retrieve and the
     * settlement read — happen with no pool connection held, and only the local settle runs inside a
     * narrow {@link org.springframework.transaction.support.TransactionTemplate} block.
     */
    @Override
    public ReconcileResult reconcile(String sessionId) {
        Session session;
        try {
            session = stripe.checkout().sessions().retrieve(sessionId);
        } catch (StripeException e) {
            log.warn("Could not retrieve Stripe session {} for reconciliation: {}", sessionId, e.getMessage());
            return new NotPaid();
        }
        if (!"paid".equals(session.getPaymentStatus())) {
            return new NotPaid();
        }
        PaymentTransaction preRead = transactions.findBySessionId(sessionId).orElse(null);
        if (preRead == null) {
            return new NotPaid();
        }
        return reconcileTx(preRead, session);
    }

    /**
     * Settle a stranded transaction whose Stripe session is confirmed paid. A {@code PENDING} record is settled to
     * {@code SUCCEEDED} (reading the real settlement); an already-{@code SUCCEEDED} record (the webhook won the race
     * but the order was left unfulfilled) hands back the fee off its stored settlement so the order can still be
     * fulfilled. A {@code FAILED}/{@code CANCELLED} record is left alone — Stripe says paid but we recorded a
     * terminal failure, which needs ops review, not an auto-fulfilment.
     */
    private ReconcileResult reconcileTx(PaymentTransaction preRead, Session session) {
        return switch (preRead.status()) {
            case PENDING -> {
                // The settlement read outside any transaction; the settle itself in a narrow one, re-checked.
                StripeSettlement read = settlementReader.readSettlement(session.getPaymentIntent());
                ReconcileResult settled = tx.execute(status -> {
                    PaymentTransaction fresh = transactions.findBySessionId(preRead.sessionId()).orElse(null);
                    if (fresh == null) {
                        return new NotPaid();
                    }
                    if (fresh.status() == PaymentTransaction.Status.SUCCEEDED) {
                        // The webhook won between the pre-read and here - same answer, settled by them.
                        return new Paid(settlementReader.feeInChargeCurrency(fresh.settlement(), fresh.chargedAmount()));
                    }
                    if (fresh.status() != PaymentTransaction.Status.PENDING) {
                        return new NotPaid();
                    }
                    StripeSettlement settlement = read;
                    Money fee = settlementReader.feeInChargeCurrency(settlement, fresh.chargedAmount());
                    if (settlement == null && session.getPaymentIntent() != null) {
                        // Same F2 guard as the webhook: keep at least the intent id, or charge.updated can
                        // never find this row and the estimated fee is permanent.
                        settlement = StripeSettlement.intentOnly(session.getPaymentIntent());
                    }
                    fresh.settleSucceeded(settlement);
                    return new Paid(fee);
                });
                yield settled == null ? new NotPaid() : settled;
            }
            case SUCCEEDED -> new Paid(settlementReader.feeInChargeCurrency(preRead.settlement(), preRead.chargedAmount()));
            case FAILED, CANCELLED -> {
                // Stripe says paid, we recorded a terminal failure. Still not auto-fulfilled - but no longer silent:
                // the Javadoc's "needs ops review" now actually produces the review signal (see F1 / the same branch
                // in StripeWebhookController.onPaid).
                log.error("Stripe reports session {} as paid but the local transaction is {} (order {}) - "
                        + "needs ops review: refund or fulfil manually", preRead.sessionId(), preRead.status(), preRead.orderId());
                tx.executeWithoutResult(status -> events.publishEvent(
                        new PaymentEvent.Unreconciled(preRead.orderId(), preRead.sessionId(), "cancelled-then-paid")));
                yield new NotPaid();
            }
        };
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Settlement> settlementFor(String sessionId) {
        PaymentTransaction tx = transactions.findBySessionId(sessionId).orElse(null);
        if (tx == null || tx.status() != PaymentTransaction.Status.SUCCEEDED || tx.settlement() == null) {
            return Optional.empty();
        }
        StripeSettlement settlement = tx.settlement();
        if (settlement.netAmount() == null || settlement.settlementCurrency() == null) {
            return Optional.empty();
        }
        Currency currency;
        try {
            currency = Currency.valueOf(settlement.settlementCurrency());
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // a settlement currency this platform does not model
        }
        return Optional.of(new Settlement(Money.of(settlement.netAmount(), currency),
                settlement.feeAmount() == null ? null : Money.of(settlement.feeAmount(), currency),
                settlement.exchangeRate(), settlement.paymentIntentId(), settlement.paymentMethodType()));
    }

    @Override
    @Transactional
    public Result<RefundResult, RefundFailure> refund(RefundRequest request) {
        PaymentTransaction tx = transactions.findBySessionId(request.sessionId()).orElse(null);
        if (tx == null || tx.status() != PaymentTransaction.Status.SUCCEEDED) {
            return Result.failure(RefundFailure.NOT_REFUNDABLE);
        }
        Money amount = request.amount();
        if (amount == null || !amount.isPositive()
                || amount.currency() != tx.chargedAmount().currency()) {
            return Result.failure(RefundFailure.INVALID_AMOUNT);
        }
        // The cap is what is LEFT of the charge, not the charge: money already refunded (from any origin —
        // the cumulative total mirrors Stripe's own amount_refunded) is not there to refund again. Checking
        // against the full charge let a second partial refund overdraw it and fail only at Stripe.
        Money alreadyRefunded = tx.refundedAmount() == null
                ? Money.zero(amount.currency())
                : Money.of(tx.refundedAmount(), amount.currency());
        if (amount.compareTo(tx.chargedAmount().subtract(alreadyRefunded)) > 0) {
            return Result.failure(RefundFailure.INVALID_AMOUNT);
        }

        int fractionDigits = amount.currency().fractionDigits();
        long minorUnits = amount.amount()
                .setScale(fractionDigits, RoundingMode.HALF_UP)
                .movePointRight(fractionDigits)
                .longValueExact();
        try {
            Session session = stripe.checkout().sessions().retrieve(request.sessionId());
            Refund refund = stripe.refunds().create(RefundCreateParams.builder()
                    .setPaymentIntent(session.getPaymentIntent())
                    .setAmount(minorUnits)
                    .putMetadata("refund_ref", request.refundRef())
                    .putMetadata("booking_reference", request.bookingReference())
                    .putMetadata("reason", truncate(request.reason() == null ? "" : request.reason()))
                    .build(),
                    // The command's stable key IS the provider idempotency key: a retried command replays the
                    // same refund instead of moving the money twice; a new decision needs a new refundRef.
                    RequestOptions.builder().setIdempotencyKey("refund:" + request.refundRef()).build());

            // The command's durable record, in the same transaction as the command itself — until this row,
            // "was payout X made?" had no answer anywhere in this system. Idempotent: a replayed refundRef
            // finds its row already written (as Stripe replays the same refund) and does not duplicate it.
            if (refunds.findByRefundRef(request.refundRef()).isEmpty()) {
                refunds.save(PaymentRefund.commanded(request.refundRef(), refund.getId(), tx.sessionId(),
                        tx.orderId(), request.bookingReference(), amount, request.actualEur(),
                        Instant.now()));
            }

            // Published inside the transaction so it rides the commit; finance settles the ledger off it and
            // deduplicates on refundRef, keeping the whole chain replay-safe.
            events.publishEvent(new PaymentEvent.Refunded(tx.orderId(), tx.sessionId(),
                    request.bookingReference(), amount, request.actualEur(), request.refundRef(),
                    request.reason()));
            log.info("Refunded {} of session {} (booking {}, refundRef {}, stripe refund {})",
                    amount, tx.sessionId(), request.bookingReference(), request.refundRef(), refund.getId());
            return Result.success(new RefundResult(refund.getId(), amount));
        } catch (StripeException e) {
            log.warn("Stripe refund failed for session {} (refundRef {}): {}", request.sessionId(),
                    request.refundRef(), e.getMessage());
            return Result.failure(RefundFailure.GATEWAY_ERROR);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefundRecord> refundFor(String refundRef) {
        return refunds.findByRefundRef(refundRef).map(refund -> {
            Currency currency;
            try {
                currency = Currency.valueOf(refund.currency());
            } catch (IllegalArgumentException e) {
                return null; // a currency this platform no longer models — unanswerable, treated as absent
            }
            return new RefundRecord(refund.refundRef(), refund.orderId(), refund.bookingReference(),
                    Money.of(refund.amount(), currency),
                    refund.actualEur() == null ? null : Money.of(refund.actualEur(), Currency.EUR),
                    refund.status() == PaymentRefund.Status.CONFIRMED,
                    refund.createdAt(), refund.confirmedAt());
        });
    }

    @Override
    @Transactional
    public void cancelSession(String sessionId) {
        // Expire at Stripe FIRST, then settle the local record. The other order left a window in which the local
        // record said CANCELLED while the customer's embedded checkout was still live and payable — the charge then
        // landed on a cancelled order (F1). Expiring first closes the window for everything except an in-flight
        // payment; the residue is caught by the PaymentEvent.Unreconciled alert.
        //
        // The expire call is still best-effort: expiring an already-terminal session throws, and that is a no-op
        // worth ignoring. It is logged at WARN rather than DEBUG when it fails for any other reason, because a
        // session that could not be expired is exactly the one that can still be paid.
        try {
            stripe.checkout().sessions().expire(sessionId);
        } catch (StripeException e) {
            log.warn("Could not expire Stripe session {} — it may still be payable: {}", sessionId, e.getMessage());
        }
        // A no-op if the record already succeeded, so a paid session is never overturned.
        transactions.findBySessionId(sessionId)
                .ifPresent(tx -> tx.settle(PaymentTransaction.Status.CANCELLED));
    }

    /**
     * The metadata Stripe surfaces on the payment: the order id + booking reference, the gross / discount / charge
     * totals, and one row per excursion line (its slug + price). Values are capped at Stripe's 500-char limit and
     * the per-line rows at a sane count so a large order can't blow the 50-key metadata limit.
     */
    private static Map<String, String> metadata(PaymentGateway.Request request) {
        List<PaymentGateway.Request.Line> lines = request.lines() == null ? List.of() : request.lines();
        Currency currency = request.amount().currency();
        BigDecimal gross = lines.stream().map(line -> line.amount().amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal charge = request.amount().amount();
        BigDecimal discount = gross.subtract(charge).max(BigDecimal.ZERO);

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("order_id", request.orderId().toString());
        metadata.put("reference", request.reference());
        metadata.put("item_count", String.valueOf(lines.size()));
        metadata.put("currency", currency.name());
        metadata.put("gross", gross.toPlainString());
        if (discount.signum() > 0) {
            metadata.put("discount", discount.toPlainString());
        }
        metadata.put("charge", charge.toPlainString());

        String slugs = lines.stream().map(PaymentGateway.Request.Line::excursionSlug).filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
        if (!slugs.isBlank()) {
            metadata.put("excursion_slugs", truncate(slugs));
        }

        int index = 1;
        for (PaymentGateway.Request.Line line : lines) {
            if (index > 40) { // keep well under Stripe's 50-key metadata cap
                break;
            }
            String slug = line.excursionSlug() == null ? "item" : line.excursionSlug();
            metadata.put("item_" + index,
                    truncate(slug + " — " + line.amount().amount().toPlainString() + " " + currency.name()));
            index++;
        }
        return metadata;
    }

    /** Stripe caps a metadata value at 500 characters. */
    private static String truncate(String value) {
        return value.length() <= 500 ? value : value.substring(0, 497) + "...";
    }
}
