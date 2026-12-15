package com.example.demo.payment.internal;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One payment session for an order — the gateway's session id, the amount, and its status. The audit/idempotency
 * record: a webhook is applied once (status moves off {@code PENDING} only once).
 */
@Entity
@Table(name = "payment_transactions", indexes = {
        @Index(name = "ux_payment_tx_session", columnList = "session_id", unique = true),
        @Index(name = "idx_payment_tx_order", columnList = "order_id")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PaymentTransaction {

    enum Status { PENDING, SUCCEEDED, FAILED, CANCELLED }

    @Id
    @Column(name = "id")
    private UUID id;

    /**
     * Optimistic-lock guard: two concurrent webhook redeliveries (e.g. {@code checkout.session.completed} and
     * {@code async_payment_succeeded}) can each load a {@code PENDING} copy and try to settle — the version makes the
     * second commit fail rather than double-settle. {@code columnDefinition} carries a DB default so
     * {@code ddl-auto=update} can add the NOT NULL column to an already-populated table.
     */
    @Version
    @Column(name = "version", columnDefinition = "bigint default 0")
    private long version;

    @Column(name = "session_id", nullable = false)
    private String sessionId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "settled_at")
    private Instant settledAt;

    /** The real Stripe settlement (charge, fee, net, card, raw response) — set once the payment succeeds. */
    @Embedded
    private StripeSettlement settlement;

    /**
     * The charge's CUMULATIVE refunded total (charge currency, major units), mirrored from Stripe's own
     * {@code amount_refunded} — SET on every refund webhook, never added to, so redeliveries and partial
     * refunds land idempotently. Null while nothing was refunded. Covers refunds from every origin: the
     * admin refund command and one made in the Stripe dashboard alike.
     */
    @Column(name = "refunded_amount", precision = 19, scale = 4)
    private BigDecimal refundedAmount;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    private PaymentTransaction(String sessionId, UUID orderId, BigDecimal amount, String currency) {
        this.id = UUID.randomUUID();
        this.sessionId = sessionId;
        this.orderId = orderId;
        this.amount = amount;
        this.currency = currency;
        this.status = Status.PENDING;
        this.createdAt = Instant.now();
    }

    static PaymentTransaction open(String sessionId, UUID orderId, BigDecimal amount, String currency) {
        return new PaymentTransaction(sessionId, orderId, amount, currency);
    }

    /** Apply a terminal status once; returns whether this call changed anything (idempotency guard). */
    boolean settle(Status terminal) {
        if (status != Status.PENDING) {
            return false;
        }
        this.status = terminal;
        this.settledAt = Instant.now();
        return true;
    }

    /**
     * Settle to {@code SUCCEEDED} once, capturing the real Stripe {@link StripeSettlement} (may be {@code null}
     * when the post-payment read failed — the payment still settles so fulfilment is never blocked).
     */
    boolean settleSucceeded(StripeSettlement settlement) {
        if (status != Status.PENDING) {
            return false;
        }
        this.status = Status.SUCCEEDED;
        this.settledAt = Instant.now();
        this.settlement = settlement;
        return true;
    }

    /** Whether the real fee (the balance transaction) has already been recorded — the {@code charge.updated} guard. */
    boolean hasSettlementFee() {
        return settlement != null && settlement.feeAmount() != null;
    }

    /** Enrich the recorded settlement once Stripe has the balance transaction (the real fee / net). Succeeded only. */
    void recordSettlement(StripeSettlement settlement) {
        if (status == Status.SUCCEEDED) {
            this.settlement = settlement;
        }
    }

    /** Record the charge's cumulative refunded total as Stripe reports it — SET semantics, idempotent. */
    void recordRefundedTotal(BigDecimal totalRefunded) {
        this.refundedAmount = totalRefunded;
        this.refundedAt = Instant.now();
    }

    /** The cumulative refunded total (charge currency) — null while nothing was refunded. */
    BigDecimal refundedAmount() {
        return refundedAmount;
    }

    UUID orderId() {
        return orderId;
    }

    String sessionId() {
        return sessionId;
    }

    /** The amount charged, as {@link Money}. */
    Money chargedAmount() {
        return Money.of(amount, Currency.valueOf(currency));
    }

    /** The recorded Stripe settlement (null when the post-payment read failed) — for deriving the fee on reconciliation. */
    StripeSettlement settlement() {
        return settlement;
    }

    Status status() {
        return status;
    }
}
