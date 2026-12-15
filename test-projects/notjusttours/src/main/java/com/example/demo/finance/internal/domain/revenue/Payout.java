package com.example.demo.finance.internal.domain.revenue;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * One manual transfer from Stripe to the company account, as the accountant recorded it. Stripe does not
 * link a manual payout to the charges it drains — a payout is only an amount — so this record IS that link:
 * the accountant enters the transfer's id and amount, and marks the revenues it covered as collected
 * against it ({@code Revenue.payoutId}). "Received with transaction X, covering the revenue of bookings
 * A, B, C" is this row plus the revenues pointing at it.
 */
@Entity(name = "FinancePayout")
@Table(name = "finance_payouts", indexes = {
        @Index(name = "ux_finance_payouts_transaction", columnList = "transaction_id", unique = true)})
public class Payout extends AbstractAggregateRoot<Payout> {

    /** The internal identity — what the revenues point at. */
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /**
     * The transfer as the outside world knows it — the Stripe payout id ({@code po_…}) or the bank
     * statement's reference, whatever the accountant reconciles against. Unique: one transfer, one record.
     */
    @Column(name = "transaction_id", nullable = false, length = 64)
    private String transactionId;

    /** What actually arrived on the company account, in EUR — the bank's figure, entered as seen. */
    @Column(name = "amount_eur", nullable = false, precision = 19, scale = 4)
    private BigDecimal amountEur;

    /** When the money landed on the account. */
    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    /** When the accountant recorded it here. */
    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    /** Who recorded it. */
    @Column(name = "recorded_by")
    private UUID recordedBy;

    protected Payout() {
        // JPA
    }

    /** The only way in: money landed and the accountant records the transfer as the bank shows it. */
    public static Payout received(String transactionId, BigDecimal amountEur, Instant receivedAt,
            UUID recordedBy, Instant now) {
        Payout payout = new Payout();
        payout.id = UUID.randomUUID();
        payout.transactionId = transactionId;
        payout.amountEur = amountEur;
        payout.receivedAt = receivedAt;
        payout.recordedAt = now;
        payout.recordedBy = recordedBy;
        return payout;
    }

    public UUID id() {
        return id;
    }

    public String transactionId() {
        return transactionId;
    }

    public BigDecimal amountEur() {
        return amountEur;
    }

    public Instant receivedAt() {
        return receivedAt;
    }

    public Instant recordedAt() {
        return recordedAt;
    }

    public UUID recordedBy() {
        return recordedBy;
    }
}
