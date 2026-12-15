package com.example.demo.finance.internal.domain.revenue;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * One refund that actually left the Stripe balance for this booking — recorded so the collectable EUR keeps
 * matching what will really arrive. Keyed by the refund command's stable {@code refundRef}, which is what
 * makes a redelivered event record nothing twice.
 */
@Embeddable
public class RevenueRefund {

    /** The refund command's stable key — the payment module deduplicates on it, and so do we. */
    @Column(name = "refund_ref", nullable = false, length = 64)
    private String refundRef;

    /** The EUR cash that left, as entered when the refund was made. */
    @Column(name = "amount_eur", precision = 19, scale = 4)
    private BigDecimal amountEur;

    /** When the refund was made. */
    @Column(name = "occurred_at")
    private Instant occurredAt;

    protected RevenueRefund() {
        // JPA
    }

    static RevenueRefund of(String refundRef, BigDecimal amountEur, Instant occurredAt) {
        RevenueRefund refund = new RevenueRefund();
        refund.refundRef = refundRef;
        refund.amountEur = amountEur;
        refund.occurredAt = occurredAt;
        return refund;
    }

    public String refundRef() {
        return refundRef;
    }

    public BigDecimal amountEur() {
        return amountEur;
    }

    public Instant occurredAt() {
        return occurredAt;
    }
}
