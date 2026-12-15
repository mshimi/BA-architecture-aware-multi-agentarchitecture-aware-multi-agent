package com.example.demo.fulfilment.internal.domain.agreement;

import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * One money movement between us and the customer. Belongs to the booking, never to a trip — refund standing and
 * the open amount are derived from these entries against {@code totalSales}.
 */
@Entity(name = "FulfilmentPayment")
@Table(name = "fulfilment_booking_payments", indexes = {
        @Index(name = "idx_fulf_payments_booking", columnList = "booking_id"),
        @Index(name = "idx_fulf_payments_payment", columnList = "payment_id")})
public class Payment {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** Which way the money moved. */
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 32)
    private Kind kind;

    /** This booking's share — not the processor total, which may cover several bookings. */
    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "amount", precision = 19, scale = 4))
    @AttributeOverride(name = "currency", column = @Column(name = "currency", length = 3))
    private Money amount;

    /** The charge or refund behind this entry, in the payment module's terms. */
    @Column(name = "payment_id")
    private String paymentId;

    /** Whether the processor payment covered only this booking or several at once. */
    @Enumerated(EnumType.STRING)
    @Column(name = "scope", length = 32)
    private Scope scope;

    /** Where this movement stands. */
    @Embedded
    private PaymentState state;

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    /** Which way the money moved. */
    public Kind kind() {
        return kind;
    }

    /** This booking's share of the movement. */
    public Money money() {
        return amount;
    }

    /** Where the movement stands. */
    public PaymentState.Status status() {
        return state == null ? null : state.status();
    }

    /** The charge or refund behind this entry, in the payment module's terms. */
    public String paymentId() {
        return paymentId;
    }

    /** Whether the processor payment covered only this booking or several at once. */
    public Scope scope() {
        return scope;
    }

    /** Where the movement stands, in full — the admin surface shows the state's own audit. */
    public PaymentState state() {
        return state;
    }

    /** Which way a movement goes. */
    public enum Kind {

        /** The customer paid us. */
        CHARGE,

        /** We paid the customer back. */
        REFUND
    }

    /** How much of the processor payment is this booking's. */
    public enum Scope {

        /** The payment settled this booking alone. */
        SINGLE_BOOKING,

        /** The payment settled several bookings; {@code amount} is this booking's slice. */
        MULTI_BOOKING
    }

    public static Payment of(Kind kind, Money amount, String paymentId, Scope scope, PaymentState state) {
        Payment payment = new Payment();
        payment.id = Ids.newId();
        payment.kind = kind;
        payment.amount = amount;
        payment.paymentId = paymentId;
        payment.scope = scope;
        payment.state = state;
        return payment;
    }
}
