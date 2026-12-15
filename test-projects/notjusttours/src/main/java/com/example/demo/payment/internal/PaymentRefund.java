package com.example.demo.payment.internal;

import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One refund of a charge — the durable record of the command, and of Stripe's confirmation of it.
 *
 * <p>Until this row existed, {@code refund(...)} persisted <em>nothing</em> per refund: the {@code refundRef}
 * lived only in Stripe's metadata and in the fired event, so nothing in this system could answer "was payout
 * X actually made?" — which is exactly the question credit's cash-out must ask before it marks a lot paid.
 * The transaction's cumulative {@code refundedAmount} says how much went back in total, never which commands
 * did it.
 *
 * <p>Two moments, two columns: {@code COMMANDED} when this system told Stripe to move the money (written in
 * the same transaction as the command), {@code CONFIRMED} when Stripe's {@code refund.created} webhook echoed
 * it back succeeded. A refund made in the Stripe dashboard skips the first moment and lands directly
 * {@code CONFIRMED} under the {@code stripe:<id>} ref namespace — recorded, but never commanded from here.
 */
@Entity
@Table(name = "payment_refunds", indexes = {
        @Index(name = "ux_payment_refunds_ref", columnList = "refund_ref", unique = true),
        @Index(name = "idx_payment_refunds_session", columnList = "session_id"),
        @Index(name = "idx_payment_refunds_order", columnList = "order_id")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PaymentRefund {

    enum Status {

        /** This system told Stripe to move the money; the webhook echo has not come back yet. */
        COMMANDED,

        /** Stripe reports the refund succeeded — the money actually moved. */
        CONFIRMED
    }

    @Id
    @Column(name = "id")
    private UUID id;

    /** The caller's stable key for the decision — what credit's cash-out verifies against. Unique. */
    @Column(name = "refund_ref", nullable = false, length = 200)
    private String refundRef;

    /** Stripe's own refund id ({@code re_…}) — null until the provider answered or echoed. */
    @Column(name = "provider_refund_id", length = 64)
    private String providerRefundId;

    @Column(name = "session_id")
    private String sessionId;

    @Column(name = "order_id")
    private UUID orderId;

    /** The booking whose ledger it settles against — null on a dashboard refund nobody attributed. */
    @Column(name = "booking_reference", length = 64)
    private String bookingReference;

    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    /** The EUR cash that left the bank, as the admin entered it — null when not stated. */
    @Column(name = "actual_eur", precision = 19, scale = 4)
    private BigDecimal actualEur;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    private PaymentRefund(String refundRef, String providerRefundId, String sessionId, UUID orderId,
            String bookingReference, Money amount, Money actualEur, Status status, Instant createdAt,
            Instant confirmedAt) {
        this.id = UUID.randomUUID();
        this.refundRef = Objects.requireNonNull(refundRef, "a refund records its ref");
        this.providerRefundId = providerRefundId;
        this.sessionId = sessionId;
        this.orderId = orderId;
        this.bookingReference = bookingReference;
        this.amount = Objects.requireNonNull(amount, "a refund moves an amount").amount();
        this.currency = amount.currency().name();
        this.actualEur = actualEur == null ? null : actualEur.amount();
        this.status = status;
        this.createdAt = createdAt;
        this.confirmedAt = confirmedAt;
    }

    /** The command this system issued — written in the same transaction that told Stripe. */
    static PaymentRefund commanded(String refundRef, String providerRefundId, String sessionId, UUID orderId,
            String bookingReference, Money amount, Money actualEur, Instant at) {
        return new PaymentRefund(refundRef, providerRefundId, sessionId, orderId, bookingReference, amount,
                actualEur, Status.COMMANDED, at, null);
    }

    /** A refund made outside this system (the dashboard) — recorded already confirmed, never commanded. */
    static PaymentRefund external(String refundRef, String providerRefundId, String sessionId, UUID orderId,
            Money amount, Money actualEur, Instant at) {
        return new PaymentRefund(refundRef, providerRefundId, sessionId, orderId, null, amount, actualEur,
                Status.CONFIRMED, at, at);
    }

    /** Stripe's webhook echoed the refund back succeeded — the money actually moved. Idempotent. */
    void confirm(String providerRefundId, Instant at) {
        if (status == Status.CONFIRMED) {
            return;
        }
        this.status = Status.CONFIRMED;
        this.confirmedAt = at;
        if (this.providerRefundId == null) {
            this.providerRefundId = providerRefundId;
        }
    }

    // ── reads ────────────────────────────────────────────────────────────────────────────────

    String refundRef() {
        return refundRef;
    }

    String providerRefundId() {
        return providerRefundId;
    }

    String sessionId() {
        return sessionId;
    }

    UUID orderId() {
        return orderId;
    }

    String bookingReference() {
        return bookingReference;
    }

    BigDecimal amount() {
        return amount;
    }

    String currency() {
        return currency;
    }

    BigDecimal actualEur() {
        return actualEur;
    }

    Status status() {
        return status;
    }

    Instant createdAt() {
        return createdAt;
    }

    Instant confirmedAt() {
        return confirmedAt;
    }
}
