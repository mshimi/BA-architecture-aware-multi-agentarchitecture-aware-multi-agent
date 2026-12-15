package com.example.demo.finance.internal.domain.revenue;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * The money coming in for one booking. Stripe collects it the moment the order is paid, so a revenue exists
 * from booking creation and asks one question: has this booking's money landed on the company account yet?
 * The accountant answers it by recording the transfer ({@link Payout}) and marking the revenues it covered.
 * The booking's own lifecycle never appears here — closing or reopening changes nothing about money already
 * charged; only the cost side cares.
 */
@Entity(name = "FinanceRevenue")
@Table(name = "finance_revenues", indexes = {
        @Index(name = "ux_finance_revenues_booking_reference", columnList = "booking_reference", unique = true),
        @Index(name = "idx_finance_revenues_order", columnList = "order_id"),
        @Index(name = "idx_finance_revenues_payout", columnList = "payout_id")})
public class Revenue extends AbstractAggregateRoot<Revenue> {

    /** The internal identity — what everything else points at. */
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** The booking this revenue belongs to, by its public reference ({@code BKG-XXXXXX}). */
    @Column(name = "booking_reference", nullable = false, length = 32)
    private String bookingReference;

    /** Where the money stands on its way from Stripe to the company account. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private RevenueStatus status;

    /** What the booking sold for, in the currency the customer was charged in. */
    @Column(name = "sales_amount", precision = 19, scale = 4)
    private BigDecimal sales;

    /** The currency the customer was charged in. */
    @Enumerated(EnumType.STRING)
    @Column(name = "sales_currency", length = 3)
    private Currency currency;

    /**
     * The net that reaches the company account for this booking, in EUR — copied from the booking (which
     * carries it as a recorded Stripe fact), never computed from a rate table here. {@code null} when no
     * settlement was readable at minting.
     */
    @Column(name = "net_sales_eur", precision = 19, scale = 4)
    private BigDecimal netSalesEur;

    /** The {@link Payout} that brought the money home — set when collected, {@code null} until then. */
    @Column(name = "payout_id")
    private UUID payoutId;

    /**
     * The refunds that actually left the Stripe balance for this booking. A credit-funded "refund" never
     * appears here — store credit moves no cash; only the payment module's real refunds do. The unique
     * {@code refund_ref} makes a redelivered event record nothing twice.
     */
    @ElementCollection
    @CollectionTable(name = "finance_revenue_refunds", joinColumns = @JoinColumn(name = "revenue_id"),
            uniqueConstraints = @UniqueConstraint(name = "ux_finance_revenue_refunds_ref",
                    columnNames = "refund_ref"))
    private List<RevenueRefund> refunds = new ArrayList<>();

    /**
     * The transaction's identity, as the Stripe dashboard shows it. One transaction is order-level — every
     * revenue of the same {@code orderId} was settled by the same charge, so the accountant matches the
     * dashboard's one payment against the group. All nullable: a booking minted before the identifiers
     * existed carries none.
     */
    @Column(name = "order_id")
    private UUID orderId;

    /** The order's public reference ({@code ORD-XXXXXX}) — the transaction's description and metadata. */
    @Column(name = "order_reference", length = 32)
    private String orderReference;

    /** The cart line the booking was minted from. */
    @Column(name = "order_item_id")
    private UUID orderItemId;

    /** The checkout session ({@code cs_…}) — the payment module's key for the charge. */
    @Column(name = "payment_session_id")
    private String paymentSessionId;

    /** The payment intent ({@code pi_…}) — the id the dashboard displays and searches by. */
    @Column(name = "payment_intent_id")
    private String paymentIntentId;

    /** How the customer paid, in Stripe's terms ({@code card}, {@code paypal}, …). */
    @Column(name = "payment_method", length = 32)
    private String paymentMethod;

    /** When the booking was created — the moment the charge existed at Stripe. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** When the status last moved. Starts as {@link #createdAt}. */
    @Column(name = "status_at", nullable = false)
    private Instant statusAt;

    protected Revenue() {
        // JPA
    }

    /**
     * The transaction behind a revenue, as one handful — what {@link #collectable} takes instead of six
     * loose parameters. Any part may be {@code null}; what is known is recorded.
     */
    public record TransactionRef(UUID orderId, String orderReference, UUID orderItemId,
            String paymentSessionId, String paymentIntentId, String paymentMethod) {
    }

    /**
     * The only way in: a booking was created off a paid order, so Stripe already holds its money.
     * {@code sales} is what it sold for (charge currency); {@code netSalesEur} the EUR net the booking
     * carries as a recorded Stripe fact — {@code null} when none was readable at minting.
     */
    public static Revenue collectable(String bookingReference, Money sales, BigDecimal netSalesEur,
            TransactionRef transaction, Instant now) {
        Revenue revenue = new Revenue();
        revenue.id = UUID.randomUUID();
        revenue.bookingReference = bookingReference;
        revenue.status = RevenueStatus.COLLECTABLE;
        revenue.sales = sales == null ? null : sales.amount();
        revenue.currency = sales == null ? null : sales.currency();
        revenue.netSalesEur = netSalesEur;
        if (transaction != null) {
            revenue.orderId = transaction.orderId();
            revenue.orderReference = transaction.orderReference();
            revenue.orderItemId = transaction.orderItemId();
            revenue.paymentSessionId = transaction.paymentSessionId();
            revenue.paymentIntentId = transaction.paymentIntentId();
            revenue.paymentMethod = transaction.paymentMethod();
        }
        revenue.createdAt = now;
        revenue.statusAt = now;
        return revenue;
    }

    // ── the one transition ───────────────────────────────────────────────────────────────────

    /**
     * The money landed on the company account with the transfer the accountant recorded as {@code payout}.
     * Marking twice against the same payout is a replayed command and a no-op; against a different one it
     * throws — a booking's money cannot arrive with two transfers.
     */
    public void collected(Payout payout, Instant now) {
        if (status == RevenueStatus.COLLECTED) {
            if (!payout.id().equals(payoutId)) {
                throw new PayoutException.AlreadyCollected(bookingReference, payoutId);
            }
            return;
        }
        this.status = RevenueStatus.COLLECTED;
        this.payoutId = payout.id();
        this.statusAt = now;
    }

    // ── refunds ──────────────────────────────────────────────────────────────────────────────

    /**
     * Cash actually left the Stripe balance for this booking. Recorded in every status — after collection it
     * reduces future balance rather than the landed transfer, but the fact still belongs here. A
     * {@code refundRef} already recorded is a replayed event and a no-op.
     */
    public void refunded(String refundRef, BigDecimal amountEur, Instant at) {
        boolean alreadyRecorded = refunds.stream()
                .anyMatch(refund -> refund.refundRef().equals(refundRef));
        if (alreadyRecorded) {
            return;
        }
        refunds.add(RevenueRefund.of(refundRef, amountEur, at));
    }

    /** The EUR that went back out for this booking — {@code ZERO} where nothing did. */
    public BigDecimal refundedEur() {
        return refunds.stream()
                .map(RevenueRefund::amountEur)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * What a transfer would actually bring home for this booking: the recorded EUR net less what was
     * refunded. Deliberately signed — Stripe keeps its fee on a refund, so a fully refunded booking leaves a
     * small negative, exactly as the Stripe balance sees it. {@code null} where no EUR net was ever recorded
     * (nothing to reconcile against).
     */
    public BigDecimal collectableEur() {
        return netSalesEur == null ? null : netSalesEur.subtract(refundedEur());
    }

    public List<RevenueRefund> refunds() {
        return List.copyOf(refunds);
    }

    public UUID id() {
        return id;
    }

    public String bookingReference() {
        return bookingReference;
    }

    public RevenueStatus status() {
        return status;
    }

    /** What the booking sold for — {@code null} when no amount is recorded. */
    public Money sales() {
        return sales == null || currency == null ? null : Money.of(sales, currency);
    }

    public BigDecimal netSalesEur() {
        return netSalesEur;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant statusAt() {
        return statusAt;
    }

    public UUID orderId() {
        return orderId;
    }

    public String orderReference() {
        return orderReference;
    }

    public UUID orderItemId() {
        return orderItemId;
    }

    public String paymentSessionId() {
        return paymentSessionId;
    }

    public String paymentIntentId() {
        return paymentIntentId;
    }

    public String paymentMethod() {
        return paymentMethod;
    }

    /** The payout that brought the money home — {@code null} while still at Stripe. */
    public UUID payoutId() {
        return payoutId;
    }
}
