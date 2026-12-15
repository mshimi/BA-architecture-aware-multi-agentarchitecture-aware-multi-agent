package com.example.demo.credit.internal.domain;

import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A customer's ask for their refundable credit back in money — the desk row; the money it asks for is HELD
 * in the movement log under {@code claim_id = id}, exactly as a checkout holds ({@code docs/actions.md},
 * "a payout request should take a hold"). Two endings, the same two an order has: the operator approves
 * (the hold settles as {@code REFUND_OUT}, {@code payoutRef} names the verified payment refund) or the
 * request is rejected / withdrawn (the hold releases). Terminal either way — a new ask is a new row.
 */
@Entity
@Table(name = "credit_payout_requests")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PayoutRequest {

    public enum Status {
        REQUESTED,
        APPROVED,
        REJECTED,
        WITHDRAWN
    }

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "amount", nullable = false)),
        @AttributeOverride(name = "currency", column = @Column(name = "currency", nullable = false, length = 3))
    })
    private Money amount;

    /** Where the money should go, in the customer's words (IBAN, PayPal, "back to my card…"). */
    @Column(name = "destination", nullable = false, length = 500)
    private String destination;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    /** The operator's word on a decision — the rejection reason, or a remark riding an approval. */
    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    /** The verified payment-refund reference an approval settled against; null until approved. */
    @Column(name = "payout_ref", length = 120)
    private String payoutRef;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    private PayoutRequest(UUID id, UUID customerId, Money amount, String destination, Instant at) {
        this.id = id;
        this.customerId = customerId;
        this.amount = amount;
        this.destination = destination;
        this.status = Status.REQUESTED;
        this.requestedAt = at;
    }

    public static PayoutRequest open(UUID id, UUID customerId, Money amount, String destination, Instant at) {
        if (amount == null || !amount.isPositive()) {
            throw new IllegalArgumentException("a payout request needs a positive amount");
        }
        if (destination == null || destination.isBlank()) {
            throw new IllegalArgumentException("a payout request needs a destination for the money");
        }
        return new PayoutRequest(id, customerId, amount, destination.trim(), at);
    }

    /** The operator paid it — {@code payoutRef} is the verified refund the money went back by. */
    public void approve(String payoutRef, String note, UUID by, Instant at) {
        requireOpen();
        this.status = Status.APPROVED;
        this.payoutRef = payoutRef;
        decide(note, by, at);
    }

    public void reject(String note, UUID by, Instant at) {
        requireOpen();
        this.status = Status.REJECTED;
        decide(note, by, at);
    }

    /** The customer took the ask back before anyone decided. */
    public void withdraw(Instant at) {
        requireOpen();
        this.status = Status.WITHDRAWN;
        this.decidedAt = at;
    }

    private void decide(String note, UUID by, Instant at) {
        this.decisionNote = note == null || note.isBlank() ? null : note.trim();
        this.decidedBy = by;
        this.decidedAt = at;
    }

    private void requireOpen() {
        if (status != Status.REQUESTED) {
            throw new CreditException.PayoutRequestNotOpen(id, status.name());
        }
    }

    public UUID id() {
        return id;
    }

    public UUID customerId() {
        return customerId;
    }

    public Money amount() {
        return amount;
    }

    public String destination() {
        return destination;
    }

    public Status status() {
        return status;
    }

    public String decisionNote() {
        return decisionNote;
    }

    public String payoutRef() {
        return payoutRef;
    }

    public Instant requestedAt() {
        return requestedAt;
    }

    public Instant decidedAt() {
        return decidedAt;
    }
}
