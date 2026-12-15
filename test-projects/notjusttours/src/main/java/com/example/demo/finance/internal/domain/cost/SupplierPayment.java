package com.example.demo.finance.internal.domain.cost;

import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * One bank transfer to one supplier in one currency, as the accountant recorded it — the record that turns
 * "money left the account" into per-service real costs. {@code amount} is the supplier-currency figure and
 * must equal the covered costs to the cent; {@code amountEur} is what actually left the EUR account — the
 * real cost, unknowable before the transfer because the rate floats — and is allocated across the covered
 * services pro-rata ({@code Cost.paidEur}).
 */
@Entity(name = "FinanceSupplierPayment")
@Table(name = "finance_supplier_payments", indexes = {
        @Index(name = "ux_finance_supplier_payments_transaction", columnList = "transaction_id", unique = true),
        @Index(name = "idx_finance_supplier_payments_supplier", columnList = "supplier_id")})
public class SupplierPayment extends AbstractAggregateRoot<SupplierPayment> {

    /** The internal identity — what the costs point at. */
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** The transfer as the bank shows it — the reference the accountant reconciles against. Unique. */
    @Column(name = "transaction_id", nullable = false, length = 64)
    private String transactionId;

    /** Who was paid. */
    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /** What was transferred, in the supplier's currency — equals the covered costs to the cent. */
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    /** The supplier's currency. */
    @Enumerated(EnumType.STRING)
    @Column(name = "currency", nullable = false, length = 3)
    private Currency currency;

    /** What actually left the EUR account — the real cost, as the bank shows it. */
    @Column(name = "amount_eur", nullable = false, precision = 19, scale = 4)
    private BigDecimal amountEur;

    /** When the money left. */
    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    /** When the accountant recorded it here. */
    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    /** Who recorded it. */
    @Column(name = "recorded_by")
    private UUID recordedBy;

    protected SupplierPayment() {
        // JPA
    }

    /** The only way in: the transfer was made and the accountant records it as the bank shows it. */
    public static SupplierPayment made(String transactionId, UUID supplierId, BigDecimal amount,
            Currency currency, BigDecimal amountEur, Instant paidAt, UUID recordedBy, Instant now) {
        SupplierPayment payment = new SupplierPayment();
        payment.id = UUID.randomUUID();
        payment.transactionId = transactionId;
        payment.supplierId = supplierId;
        payment.amount = amount;
        payment.currency = currency;
        payment.amountEur = amountEur;
        payment.paidAt = paidAt;
        payment.recordedAt = now;
        payment.recordedBy = recordedBy;
        return payment;
    }

    public UUID id() {
        return id;
    }

    public String transactionId() {
        return transactionId;
    }

    public UUID supplierId() {
        return supplierId;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return currency;
    }

    public BigDecimal amountEur() {
        return amountEur;
    }

    public Instant paidAt() {
        return paidAt;
    }

    public Instant recordedAt() {
        return recordedAt;
    }

    public UUID recordedBy() {
        return recordedBy;
    }
}
