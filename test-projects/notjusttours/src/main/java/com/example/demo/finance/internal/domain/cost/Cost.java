package com.example.demo.finance.internal.domain.cost;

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
 * The money going out for ONE service — a trip, a ride — owed to its supplier in the supplier's own
 * currency. Per service and never per booking: a two-ride transfer owes two companies in possibly two
 * currencies, and a summed figure would be a rate somebody invented.
 *
 * <p>The quoted figure here is what the supplier is owed; the REAL cost is {@link #paidEur} — what actually
 * left the EUR account when the transfer was made, recorded at payment time because the rate floats until
 * the money moves.
 *
 * <p>Costs follow the booking's lifecycle: minted when it closes (figures final), voided if it reopens,
 * revived on re-close — and from the moment payment starts, the booking is blocked in fulfilment so nothing
 * changes under money already on its way.
 */
@Entity(name = "FinanceCost")
@Table(name = "finance_costs", indexes = {
        @Index(name = "ux_finance_costs_service", columnList = "service_id", unique = true),
        @Index(name = "idx_finance_costs_booking", columnList = "booking_reference"),
        @Index(name = "idx_finance_costs_supplier", columnList = "supplier_id"),
        @Index(name = "idx_finance_costs_status", columnList = "status"),
        @Index(name = "idx_finance_costs_payment", columnList = "supplier_payment_id")})
public class Cost extends AbstractAggregateRoot<Cost> {

    /** The internal identity — what the payment flow selects by. */
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** The booking this service belongs to, by its public reference ({@code BKG-XXXXXX}). */
    @Column(name = "booking_reference", nullable = false, length = 32)
    private String bookingReference;

    /** The trip or ride this cost pays for — one cost per service, ever (the unique key). */
    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    /** Who is owed. */
    @Column(name = "supplier_id")
    private UUID supplierId;

    /** What the supplier is owed, in their own currency — the agreed figure, not the real EUR cost. */
    @Column(name = "amount", precision = 19, scale = 4)
    private BigDecimal amount;

    /** The supplier's currency. */
    @Enumerated(EnumType.STRING)
    @Column(name = "currency", length = 3)
    private Currency currency;

    /** Where this service's money stands. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private CostStatus status;

    /**
     * The real cost: this service's share of the EUR that actually left the account, recorded at payment
     * time. {@code null} until paid — it cannot be known earlier, the rate floats until the money moves.
     */
    @Column(name = "paid_eur", precision = 19, scale = 4)
    private BigDecimal paidEur;

    /** The {@link SupplierPayment} that paid it — set when paid, {@code null} until then. */
    @Column(name = "supplier_payment_id")
    private UUID supplierPaymentId;

    /** When the booking first closed and this became payable. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** When the status last moved. */
    @Column(name = "status_at", nullable = false)
    private Instant statusAt;

    protected Cost() {
        // JPA
    }

    /** The only way in: the booking closed with final figures, so this service's supplier can be paid. */
    public static Cost payable(String bookingReference, UUID serviceId, UUID supplierId, Money cost,
            Instant closedAt) {
        Cost payable = new Cost();
        payable.id = UUID.randomUUID();
        payable.bookingReference = bookingReference;
        payable.serviceId = serviceId;
        payable.supplierId = supplierId;
        payable.amount = cost == null ? null : cost.amount();
        payable.currency = cost == null ? null : cost.currency();
        payable.status = CostStatus.PAYABLE;
        payable.createdAt = closedAt;
        payable.statusAt = closedAt;
        return payable;
    }

    // ── event-driven moves (moment-guarded: stale deliveries are dropped, not errors) ─────────

    /**
     * The booking closed again ({@code at} is the closing's own moment): back to {@code PAYABLE} with the
     * new final figures — one cost per service, so a re-close revives rather than duplicates. An {@code at}
     * older than the last move is a stale delivery and a no-op; a re-close reaching money already moving
     * throws — the two modules disagree and that must surface, not be recorded over.
     */
    public void reinstate(UUID supplierId, Money cost, Instant at) {
        if (at.isBefore(statusAt)) {
            return;
        }
        if (status == CostStatus.IN_PAYMENT || status == CostStatus.PAID) {
            throw new IllegalStateException("cost of service " + serviceId + " (" + bookingReference + ") is "
                    + status + " — a closed booking cannot restate figures whose payment began");
        }
        this.supplierId = supplierId;
        this.amount = cost == null ? null : cost.amount();
        this.currency = cost == null ? null : cost.currency();
        this.status = CostStatus.PAYABLE;
        this.statusAt = at;
    }

    /**
     * The booking reopened before payment started ({@code at} is the reopening's own moment) — this cost
     * must not be paid. Already {@code VOIDED} or older than the last move is a stale delivery and a no-op;
     * reaching money already moving throws, as above.
     */
    public void voided(Instant at) {
        if (status == CostStatus.VOIDED || at.isBefore(statusAt)) {
            return;
        }
        if (status != CostStatus.PAYABLE) {
            throw new IllegalStateException("cost of service " + serviceId + " (" + bookingReference + ") is "
                    + status + " — a reopened booking cannot reach money whose payment began");
        }
        this.status = CostStatus.VOIDED;
        this.statusAt = at;
    }

    // ── the accountant's moves (strict: a wrong command is refused, not smoothed over) ────────

    /** Payment is underway — the booking is being blocked in the same act. Payable only. */
    public void startPayment(Instant now) {
        if (status != CostStatus.PAYABLE) {
            throw new CostException.NotPayable(bookingReference, status);
        }
        this.status = CostStatus.IN_PAYMENT;
        this.statusAt = now;
    }

    /**
     * The money left the account: {@code eurShare} is this service's slice of the transfer's real EUR.
     * Confirming twice against the same payment is a replayed command and a no-op; against a different one
     * it throws — one service's money cannot leave with two transfers.
     */
    public void paid(SupplierPayment payment, BigDecimal eurShare, Instant now) {
        if (status == CostStatus.PAID) {
            if (!payment.id().equals(supplierPaymentId)) {
                throw new IllegalStateException("cost of service " + serviceId + " (" + bookingReference
                        + ") was already paid with payment " + supplierPaymentId
                        + " — not " + payment.transactionId());
            }
            return;
        }
        if (status != CostStatus.IN_PAYMENT) {
            throw new CostException.NotInPayment(bookingReference, status);
        }
        this.status = CostStatus.PAID;
        this.paidEur = eurShare;
        this.supplierPaymentId = payment.id();
        this.statusAt = now;
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public String bookingReference() {
        return bookingReference;
    }

    public UUID serviceId() {
        return serviceId;
    }

    public UUID supplierId() {
        return supplierId;
    }

    /** What the supplier is owed — {@code null} when no figure is recorded. */
    public Money owed() {
        return amount == null || currency == null ? null : Money.of(amount, currency);
    }

    public CostStatus status() {
        return status;
    }

    public BigDecimal paidEur() {
        return paidEur;
    }

    public UUID supplierPaymentId() {
        return supplierPaymentId;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant statusAt() {
        return statusAt;
    }
}
