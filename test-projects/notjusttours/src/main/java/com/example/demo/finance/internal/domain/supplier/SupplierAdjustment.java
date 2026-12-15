package com.example.demo.finance.internal.domain.supplier;

import com.example.demo.finance.internal.domain.cost.SupplierPayment;
import com.example.demo.shared.domain.money.Currency;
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
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * One signed entry on a supplier's account: positive means we owe the supplier more (a booking paid to
 * them wrongly must be paid again), negative means they owe us (a complaint on a delivered trip they have
 * to bear). It exists because a BLOCKED booking refuses every change — money already moved against its
 * figures — so the correction lives here and rides along with the supplier's next payment, added to or
 * deducted from the transfer.
 *
 * <p>Always says why ({@link #reason}) and, where it is about one service, which ({@link #serviceId} +
 * {@link #serviceType}) — an accountant reading the next payment's breakdown must not have to guess.
 */
@Entity(name = "FinanceSupplierAdjustment")
@Table(name = "finance_supplier_adjustments", indexes = {
        @Index(name = "idx_finance_adjustments_supplier", columnList = "supplier_id"),
        @Index(name = "idx_finance_adjustments_status", columnList = "status"),
        @Index(name = "idx_finance_adjustments_payment", columnList = "supplier_payment_id")})
public class SupplierAdjustment extends AbstractAggregateRoot<SupplierAdjustment> {

    /** The internal identity — what the payment flow selects by. */
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** Whose account this entry sits on. */
    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /**
     * The signed figure, in the supplier's currency: positive adds to their next payment, negative is
     * deducted from it. Never zero.
     */
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    /** The supplier's currency — an entry only rides with a payment in the same one. */
    @Enumerated(EnumType.STRING)
    @Column(name = "currency", nullable = false, length = 3)
    private Currency currency;

    /** Why the money moves — written for whoever reads the payment breakdown later. */
    @Column(name = "reason", nullable = false, length = 1000)
    private String reason;

    /** The service this is about, where it is about one — {@code null} on an account-level correction. */
    @Column(name = "service_id")
    private UUID serviceId;

    /** What kind of service that is. */
    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", length = 16)
    private ServiceType serviceType;

    /** The booking the service belongs to, for the reader — {@code null} where none applies. */
    @Column(name = "booking_reference", length = 32)
    private String bookingReference;

    /** Where the entry stands. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private AdjustmentStatus status;

    /** The {@link SupplierPayment} it rode along with — set when settled, {@code null} until then. */
    @Column(name = "supplier_payment_id")
    private UUID supplierPaymentId;

    /**
     * The entry's signed share of the EUR that actually moved with that payment — its real effect on the
     * account, recorded at settlement like every real cost.
     */
    @Column(name = "settled_eur", precision = 19, scale = 4)
    private BigDecimal settledEur;

    /** Who entered it. */
    @Column(name = "created_by")
    private UUID createdBy;

    /** When it was entered. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** When the status last moved. */
    @Column(name = "status_at", nullable = false)
    private Instant statusAt;

    protected SupplierAdjustment() {
        // JPA
    }

    /** The only way in: a correction is entered, open until it rides with a payment. */
    public static SupplierAdjustment open(UUID supplierId, Money amount, String reason, UUID serviceId,
            ServiceType serviceType, String bookingReference, UUID createdBy, Instant now) {
        SupplierAdjustment adjustment = new SupplierAdjustment();
        adjustment.id = UUID.randomUUID();
        adjustment.supplierId = supplierId;
        adjustment.amount = amount.amount();
        adjustment.currency = amount.currency();
        adjustment.reason = reason;
        adjustment.serviceId = serviceId;
        adjustment.serviceType = serviceType;
        adjustment.bookingReference = bookingReference;
        adjustment.status = AdjustmentStatus.OPEN;
        adjustment.createdBy = createdBy;
        adjustment.createdAt = now;
        adjustment.statusAt = now;
        return adjustment;
    }

    /**
     * The entry rode along with {@code payment}: {@code eurEffect} is its signed share of the EUR that
     * moved. Settling twice against the same payment is a replayed command and a no-op; against a different
     * one, or after cancellation, it throws.
     */
    public void settle(SupplierPayment payment, BigDecimal eurEffect, Instant now) {
        if (status == AdjustmentStatus.SETTLED) {
            if (!payment.id().equals(supplierPaymentId)) {
                throw new SupplierAdjustmentException.NotOpen(id, status);
            }
            return;
        }
        if (status != AdjustmentStatus.OPEN) {
            throw new SupplierAdjustmentException.NotOpen(id, status);
        }
        this.status = AdjustmentStatus.SETTLED;
        this.supplierPaymentId = payment.id();
        this.settledEur = eurEffect;
        this.statusAt = now;
    }

    /** Withdraw a wrongly entered entry — open only; a settled one already moved money and stands forever. */
    public void cancel(Instant now) {
        if (status != AdjustmentStatus.OPEN) {
            throw new SupplierAdjustmentException.NotOpen(id, status);
        }
        this.status = AdjustmentStatus.CANCELLED;
        this.statusAt = now;
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID supplierId() {
        return supplierId;
    }

    /** The signed figure in the supplier's currency. */
    public Money amount() {
        return Money.of(amount, currency);
    }

    public String reason() {
        return reason;
    }

    public UUID serviceId() {
        return serviceId;
    }

    public ServiceType serviceType() {
        return serviceType;
    }

    public String bookingReference() {
        return bookingReference;
    }

    public AdjustmentStatus status() {
        return status;
    }

    public UUID supplierPaymentId() {
        return supplierPaymentId;
    }

    public BigDecimal settledEur() {
        return settledEur;
    }

    public UUID createdBy() {
        return createdBy;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant statusAt() {
        return statusAt;
    }
}
