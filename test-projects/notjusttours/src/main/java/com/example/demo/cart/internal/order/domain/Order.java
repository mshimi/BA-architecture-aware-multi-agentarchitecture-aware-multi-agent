package com.example.demo.cart.internal.order.domain;

import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.OrderEvent;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for an order — one checkout the customer pays for all together. It groups a subset of the
 * owner's cart items (the shared-row model: an {@link OrderItem} <em>is</em> the {@link CartItem} row, linked via
 * the {@code order_items} join table), and carries the commercial state layered on during checkout: the payment
 * currency, an optional promo, the frozen charge total, and the payment reference.
 *
 * <p>The order and all its items live and die together on <strong>one validity window</strong> — no partial
 * expiry. {@link #status} + {@link #validUntil} / {@link #payUntil} define validity ({@link #isValid()}), enforced
 * lazily on every access. Mutators guard the legal source state and raise {@link OrderEvent}s.
 */
@Entity
@Table(name = "orders")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends AbstractAggregateRoot<Order> {

    @Id
    private UUID id;

    /**
     * Optimistic-lock guard against a concurrent payment confirmation and reconciliation both fulfilling the same
     * order. {@code columnDefinition} carries a DB default so {@code ddl-auto=update} can add the NOT NULL column to
     * an already-populated {@code orders} table.
     */
    @Version
    @Column(name = "version", columnDefinition = "bigint default 0")
    private long version;

    /**
     * The optimistic-lock counter, readable so the payment-initiate flow can prove the order did not
     * change between its pricing transaction and its freeze transaction (A13): the Stripe session in
     * between was opened for THIS version's charge, and freezing a different version would collect a
     * different amount than the customer was shown.
     */
    public long version() {
        return version;
    }

    /** The human order reference ({@code ORD-XXXXXX}) — its own series, never a booking reference. */
    @Column(name = "reference", nullable = false, unique = true)
    private String reference;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    /** Checkout is customers-only, so this is always {@link OwnerType#CUSTOMER}; kept for symmetry + merge. */
    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false)
    private OwnerType ownerType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private OrderStatus status;

    /** End of the CHECKOUT window. */
    @Column(name = "valid_until", nullable = false)
    private Instant validUntil;

    /** End of the AWAITING_PAYMENT window (the deadline handed to the cashier); null before freeze. */
    @Column(name = "pay_until")
    private Instant payUntil;

    // ── ON-REQUEST branch (docs/features/on-request-booking.md) ──────────────────────────────────────────

    /**
     * Whether this order must be supplier-confirmed before it may be paid — set at creation from the item
     * partition (every line of a request-order froze {@code onRequest = true} at add-to-cart). The checkout
     * splits a mixed selection into two orders, so this is a whole-order fact, never per line.
     */
    @Column(name = "confirmation_required", nullable = false, columnDefinition = "boolean default false")
    private boolean confirmationRequired;

    /** End of the CONFIRMATION_REQUESTED window — the supplier must answer by then; null off the request branch. */
    @Column(name = "answer_until")
    private Instant answerUntil;

    /** End of the CONFIRMED window — the customer must pay by then; null before the supplier's yes. */
    @Column(name = "confirmed_until")
    private Instant confirmedUntil;

    /** When the customer submitted the request; null off the request branch. */
    @Column(name = "requested_at")
    private Instant requestedAt;

    /** When the supplier's answer (accept or decline) was recorded; null while unanswered. */
    @Column(name = "answered_at")
    private Instant answeredAt;

    /** Who recorded the answer (an admin email in v1 — admin-mediated; a supplier login later). */
    @Column(name = "answered_by")
    private String answeredBy;

    /** The optional note recorded with the answer (e.g. the supplier's reason for declining). */
    @Column(name = "answer_note", length = 1000)
    private String answerNote;

    /** When the approaching-deadline reminder went out (§6.5), or null — at most one per request. */
    @Column(name = "deadline_reminder_sent_at")
    private Instant deadlineReminderSentAt;

    /** The customer's chosen settlement currency. */
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_currency", nullable = false)
    private Currency paymentCurrency;

    @Column(name = "promo_code_id")
    private UUID promoCodeId;

    /**
     * The code as the customer typed it (normalized by the promocode module). Kept alongside the id because
     * re-resolving the discount needs the code — eligibility is answered per code string, per line — and payment
     * initiation re-runs that resolution so an exhausted or deactivated code is caught before money moves.
     */
    @Column(name = "promo_code")
    private String promoCode;

    @Column(name = "promo_percentage")
    private Integer promoPercentage;

    /** Frozen total discount, in {@link #paymentCurrency}; null when no promo applied. */
    @Column(name = "discount_total")
    private BigDecimal discountTotal;

    /** Frozen amount to charge, set on {@link #freezeForPayment}. */
    @Column(name = "charge_total")
    private BigDecimal chargeTotal;

    /** Store credit applied in {@link #paymentCurrency}; null when no credit used. */
    @Column(name = "credit_used_amount", precision = 19, scale = 4)
    private BigDecimal creditUsedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "credit_used_currency", length = 3)
    private Currency creditUsedCurrency;

    /** Whether the customer opted in to applying store credit at payment. */
    @Column(name = "use_credit")
    private boolean useCredit;

    /**
     * The per-line gross in {@link #paymentCurrency} as frozen at {@link #freezeForPayment} — the FX snapshot the
     * settlement is computed from, so fulfilment never re-converts at a later rate. Null on orders that predate the
     * snapshot; {@link #settle} falls back to conversion for those.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "frozen_line_gross")
    private FrozenLineGross frozenLineGross;

    /** The payment session / intent id from the cashier; null before freeze. */
    @Column(name = "payment_intent_ref")
    private String paymentIntentRef;

    @Column(name = "superseded_by_order_id")
    private UUID supersededByOrderId;

    /** The processor fee reported with the payment confirmation, in {@link #processorFeeCurrency}; null pre-payment. */
    @Column(name = "processor_fee")
    private BigDecimal processorFee;

    @Enumerated(EnumType.STRING)
    @Column(name = "processor_fee_currency")
    private Currency processorFeeCurrency;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "frozen_at")
    private Instant frozenAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    /**
     * When a payment that landed after the payment window was refused (A3). Null for every normal order. It exists
     * to make the refusal <strong>durable</strong>: the refusal is otherwise only a log line, and the startup
     * reconciliation — which deliberately honours EXPIRED / PAYMENT_FAILED orders whose session Stripe still reports
     * as paid — would fulfil the order on the next restart, leaving the customer with both the refund ops issued and
     * the bookings. {@code findStranded()} excludes orders carrying this stamp.
     */
    @Column(name = "late_payment_refused_at")
    private Instant latePaymentRefusedAt;

    /**
     * The purchased items, held through the read-only {@link OrderItem} view but persisted as the concrete
     * {@link CartItem} rows (its only implementer), linked via the {@code order_items} join table so the item is
     * shared, not copied. {@code @ManyToMany} (not {@code @OneToMany}) on purpose: an item can be referenced by
     * more than one order over its supersede history (the old superseded order still points at it while the new
     * active order takes it), so the join table must <strong>not</strong> carry a unique constraint on the item.
     * The single-holder rule is enforced in the checkout use case (supersede), and cart visibility keys off PAID.
     */
    @ManyToMany(targetEntity = CartItem.class, cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @JoinTable(
            name = "order_items",
            joinColumns = @JoinColumn(name = "order_id"),
            inverseJoinColumns = @JoinColumn(name = "order_item_id"),
            // Postgres does not index FK columns by itself, and the cart's every read anti-joins on
            // order_item_id (cart I4) — without this, that was a sequential scan per storefront page.
            indexes = @jakarta.persistence.Index(name = "idx_order_items_cart_item", columnList = "order_item_id"))
    private List<OrderItem> items = new ArrayList<>();

    private Order(UUID id, String reference, UUID ownerId, OwnerType ownerType, Currency paymentCurrency,
            long validityMinutes, List<OrderItem> items, boolean confirmationRequired, Instant now) {
        this.id = id;
        this.reference = reference;
        this.ownerId = ownerId;
        this.ownerType = ownerType;
        this.paymentCurrency = paymentCurrency;
        this.status = OrderStatus.CHECKOUT;
        this.confirmationRequired = confirmationRequired;
        this.createdAt = now;
        this.validUntil = this.createdAt.plus(validityMinutes, ChronoUnit.MINUTES);
        this.items = new ArrayList<>(items);
        registerEvent(new OrderEvent.Created(id));
    }

    /** Open a new checkout order over {@code items} for {@code ownerId}, valid for {@code validityMinutes}. */
    public static Order create(String reference, UUID ownerId, Currency paymentCurrency, long validityMinutes,
            List<OrderItem> items, Instant now) {
        return create(reference, ownerId, paymentCurrency, validityMinutes, items, false, now);
    }

    /**
     * The same, with the ON-REQUEST fact: {@code confirmationRequired = true} opens a request-order — one the
     * customer submits to the supplier instead of paying, per the checkout partition over the items' frozen
     * {@code onRequest} flags.
     */
    public static Order create(String reference, UUID ownerId, Currency paymentCurrency, long validityMinutes,
            List<OrderItem> items, boolean confirmationRequired, Instant now) {
        return new Order(Ids.newId(), reference, ownerId, OwnerType.CUSTOMER, paymentCurrency,
                validityMinutes, items, confirmationRequired, now);
    }

    // ── validity ───────────────────────────────────────────────────────────────

    /**
     * Live for checkout / request / payment: CHECKOUT within {@code validUntil}, CONFIRMATION_REQUESTED within
     * {@code answerUntil}, CONFIRMED within {@code confirmedUntil}, or AWAITING_PAYMENT within {@code payUntil}.
     */
    public boolean isValid(Instant now) {
        return switch (status) {
            case CHECKOUT -> now.isBefore(validUntil);
            case CONFIRMATION_REQUESTED -> answerUntil != null && now.isBefore(answerUntil);
            case CONFIRMED -> confirmedUntil != null && now.isBefore(confirmedUntil);
            case AWAITING_PAYMENT -> payUntil != null && now.isBefore(payUntil);
            default -> false;
        };
    }

    /**
     * Editable during the CHECKOUT window (promo / currency / booking fields) — and during the CONFIRMED
     * window: on the on-request branch no money has moved yet either, and payment initiation re-resolves the
     * promo / re-reserves credit through these same mutators before it freezes.
     */
    private void requireEditable(Instant now) {
        if ((status != OrderStatus.CHECKOUT && status != OrderStatus.CONFIRMED) || !isValid(now)) {
            throw new OrderException.NotEditable(id);
        }
    }

    // ── checkout mutations (CHECKOUT only) ───────────────────────────────────────

    /**
     * Attach a validated promo: its code id, granted {@code percentage} and the {@code eligibleLineSales} (each in
     * this order's {@link #paymentCurrency}) that it matched. The frozen total discount is computed here — the
     * discount math lives in the domain ({@link PromoDiscount}), not the use case.
     */
    public void applyPromo(UUID promoCodeId, String code, int percentage, List<BigDecimal> eligibleLineSales,
            Instant now) {
        applyPromo(promoCodeId, code, percentage, eligibleLineSales, null, null, now);
    }

    /** The same, for a code that caps what it may take off. See {@link PromoDiscount#of}. */
    public void applyPromo(UUID promoCodeId, String code, int percentage, List<BigDecimal> eligibleLineSales,
            BigDecimal maxDiscount, com.example.demo.shared.domain.money.Currency capCurrency, Instant now) {
        requireEditable(now);
        PromoDiscount discount = PromoDiscount.of(promoCodeId, percentage, eligibleLineSales, paymentCurrency,
                maxDiscount, capCurrency);
        this.promoCodeId = discount.promoCodeId();
        this.promoCode = code;
        this.promoPercentage = discount.percentage();
        this.discountTotal = discount.total();
    }

    /** Clear any applied promo. */
    public void removePromo(Instant now) {
        requireEditable(now);
        this.promoCodeId = null;
        this.promoCode = null;
        this.promoPercentage = null;
        this.discountTotal = null;
    }

    /** Change the settlement currency (clears a frozen discount total — it is recomputed on the next apply). */
    public void changeCurrency(Currency currency, Instant now) {
        requireEditable(now);
        this.paymentCurrency = currency;
        this.discountTotal = null;
        this.promoCodeId = null;
        this.promoCode = null;
        this.promoPercentage = null;
    }

    /** Opt in to applying available store credit at payment. */
    public void enableCredit(Instant now) {
        requireEditable(now);
        this.useCredit = true;
    }

    /** Opt out of applying store credit; clears any previously recorded usage. */
    public void disableCredit(Instant now) {
        requireEditable(now);
        this.useCredit = false;
        this.creditUsedAmount = null;
        this.creditUsedCurrency = null;
    }

    public boolean useCredit() {
        return useCredit;
    }

    /**
     * Record the store credit applied to this order.
     *
     * <p>Guarded like its siblings, which it was not: every other method that touches the order's money calls
     * {@code requireEditable()} and this one did not, so a frozen or paid order could still have its credit
     * figure rewritten. Safe to add — it runs before {@code freezeForPayment}, while the order is still
     * {@code CHECKOUT}.
     *
     * <p>Takes {@link Money} rather than a bare amount so a figure in the wrong currency cannot slip in
     * silently and be relabelled as the payment currency on the way past.
     */
    public void applyCreditUsage(Money creditInPaymentCurrency, Instant now) {
        requireEditable(now);
        if (creditInPaymentCurrency.currency() != paymentCurrency) {
            throw new IllegalArgumentException("credit is applied in " + paymentCurrency + " but "
                    + creditInPaymentCurrency.currency() + " was given");
        }
        this.creditUsedAmount = creditInPaymentCurrency.amount();
        this.creditUsedCurrency = paymentCurrency;
    }

    /** The credit used on this order, or zero. */
    public Money creditUsed() {
        if (creditUsedAmount == null || creditUsedAmount.signum() == 0) {
            return Money.of(BigDecimal.ZERO, paymentCurrency);
        }
        return Money.of(creditUsedAmount, creditUsedCurrency == null ? paymentCurrency : creditUsedCurrency);
    }

    // ── lifecycle transitions ────────────────────────────────────────────────────

    /**
     * Freeze for payment: CHECKOUT → AWAITING_PAYMENT, opening a fresh {@code payMinutes} window.
     *
     * <p>{@code lineGross} is the per-line gross in {@link #paymentCurrency} that {@code chargeTotal} was computed
     * from — frozen alongside it so the settlement is a split of what the customer actually paid rather than a
     * re-conversion at fulfilment-time rates. See {@link FrozenLineGross}.
     */
    public void freezeForPayment(long payMinutes, BigDecimal chargeTotal, String paymentIntentRef,
            FrozenLineGross lineGross, Instant now) {
        // CHECKOUT is the instant path; CONFIRMED is the on-request path after the supplier's yes — payment
        // enters identically from both (docs/features/on-request-booking.md §4).
        if ((status != OrderStatus.CHECKOUT && status != OrderStatus.CONFIRMED) || !isValid(now)) {
            throw new OrderException.NotEditable(id);
        }
        this.status = OrderStatus.AWAITING_PAYMENT;
        this.frozenAt = now;
        this.payUntil = this.frozenAt.plus(payMinutes, ChronoUnit.MINUTES);
        this.chargeTotal = chargeTotal;
        this.frozenLineGross = lineGross == null ? FrozenLineGross.empty() : lineGross;
        this.paymentIntentRef = paymentIntentRef;
    }

    /**
     * Confirm payment: AWAITING_PAYMENT (within window) → PAID, storing the processor {@code fee} for the
     * settlement the fulfilment side reads back. Raises {@link OrderEvent.Paid}.
     */
    public void markPaid(Money fee, Instant now) {
        this.status = OrderStatus.PAID;
        this.paidAt = now;
        storeFee(fee);
        registerEvent(new OrderEvent.Paid(id));
    }

    /**
     * Fulfil an order whose payment was confirmed at the gateway but never delivered by the webhook — the startup
     * reconciliation path. Unlike {@link #markPaid} (the in-window webhook path), this deliberately honours a
     * genuinely-paid order even after its payment window lapsed ({@code EXPIRED} / {@code PAYMENT_FAILED}), because
     * the customer did pay. Already {@code PAID} is a no-op (idempotent — an earlier fee is never overwritten); a
     * {@code SUPERSEDED} or still-{@code CHECKOUT} order is not fulfillable this way. Raises {@link OrderEvent.Paid}.
     */
    public void reconcilePaid(Money fee, Instant now) {
        if (status == OrderStatus.PAID) {
            return; // already fulfilled — idempotent
        }
        if (status != OrderStatus.AWAITING_PAYMENT && status != OrderStatus.EXPIRED
                && status != OrderStatus.PAYMENT_FAILED) {
            throw new IllegalStateException("order " + id + " is " + status + " — cannot reconcile to paid");
        }
        this.status = OrderStatus.PAID;
        this.paidAt = now;
        storeFee(fee);
        registerEvent(new OrderEvent.Paid(id));
    }

    private void storeFee(Money fee) {
        if (fee != null) {
            this.processorFee = fee.amount();
            this.processorFeeCurrency = fee.currency();
        }
    }

    /** Record a failed / cancelled payment — the customer may start a new checkout. */
    public void markPaymentFailed() {
        this.status = OrderStatus.PAYMENT_FAILED;
        registerEvent(new OrderEvent.PaymentFailed(id));
    }

    /** Displace this order in full because a newer checkout took one of its items. */
    public void supersede(UUID byOrderId) {
        this.status = OrderStatus.SUPERSEDED;
        this.supersededByOrderId = byOrderId;
        registerEvent(new OrderEvent.Superseded(id, byOrderId));
    }

    /** Stamp this order expired (its window elapsed unpaid / unanswered / unpaid-after-yes). */
    public void expire() {
        // The supplier had said yes and the customer never paid: they deserve the stand-down note. An
        // unanswered request expires with only the generic event — nothing was ever committed.
        boolean lapsedAfterYes = status == OrderStatus.CONFIRMED;
        this.status = OrderStatus.EXPIRED;
        registerEvent(new OrderEvent.Expired(id));
        if (lapsedAfterYes) {
            registerEvent(new OrderEvent.RequestLapsed(id));
        }
    }

    // ── ON-REQUEST transitions (docs/features/on-request-booking.md §4) ─────────────────────────────────

    /**
     * Submit this order to the supplier: CHECKOUT → CONFIRMATION_REQUESTED, opening the {@code answerMinutes}
     * window the supplier must answer within. Gates: this must be a request-order
     * ({@link #confirmationRequired()}), still in its checkout window, with every item's booking fields
     * complete — the supplier commits to a fully-described booking, never a half-filled one. Raises
     * {@link OrderEvent.ConfirmationRequested}.
     */
    public void submitRequest(long answerMinutes, Instant now) {
        if (!confirmationRequired) {
            throw new OrderException.RequestNotAllowed(id, "this order pays instantly — nothing to submit");
        }
        if (status != OrderStatus.CHECKOUT || !isValid(now)) {
            throw new OrderException.NotEditable(id);
        }
        if (!allItemsBookingComplete()) {
            throw new OrderException.RequestNotAllowed(id, "booking fields are not complete");
        }
        this.status = OrderStatus.CONFIRMATION_REQUESTED;
        this.requestedAt = now;
        this.answerUntil = now.plus(answerMinutes, ChronoUnit.MINUTES);
        registerEvent(new OrderEvent.ConfirmationRequested(id));
    }

    /**
     * Record the supplier's yes: CONFIRMATION_REQUESTED → CONFIRMED, opening the {@code confirmedMinutes}
     * window the customer must pay within. {@code by} is who recorded it (an admin in v1 — admin-mediated),
     * {@code note} an optional remark. Raises {@link OrderEvent.RequestAccepted}.
     */
    public void acceptRequest(long confirmedMinutes, String note, String by, Instant now) {
        requireAnswerable(now);
        this.status = OrderStatus.CONFIRMED;
        this.answeredAt = now;
        this.answeredBy = by;
        this.answerNote = note;
        this.confirmedUntil = now.plus(confirmedMinutes, ChronoUnit.MINUTES);
        registerEvent(new OrderEvent.RequestAccepted(id));
    }

    /**
     * Record the supplier's no: CONFIRMATION_REQUESTED → DECLINED. Terminal — nothing was charged, the items
     * release when their holds lapse. Raises {@link OrderEvent.RequestDeclined}.
     */
    public void declineRequest(String note, String by, Instant now) {
        requireAnswerable(now);
        this.status = OrderStatus.DECLINED;
        this.answeredAt = now;
        this.answeredBy = by;
        this.answerNote = note;
        registerEvent(new OrderEvent.RequestDeclined(id));
    }

    /** Answerable while CONFIRMATION_REQUESTED within its window; anything else is a conflict. */
    private void requireAnswerable(Instant now) {
        if (status != OrderStatus.CONFIRMATION_REQUESTED || !isValid(now)) {
            throw new OrderException.NotEditable(id);
        }
    }

    /**
     * The customer withdraws their own request before paying: CONFIRMATION_REQUESTED | CONFIRMED →
     * CANCELLED. Terminal, nothing was charged; the items release as their holds lapse, exactly like a
     * decline. Allowed after the supplier's yes too — until money moves, the booking is the customer's to
     * walk away from — and the supplier is stood down through {@link OrderEvent.RequestWithdrawn}.
     */
    public void cancelRequest(Instant now) {
        if ((status != OrderStatus.CONFIRMATION_REQUESTED && status != OrderStatus.CONFIRMED)
                || !isValid(now)) {
            throw new OrderException.NotEditable(id);
        }
        this.status = OrderStatus.CANCELLED;
        registerEvent(new OrderEvent.RequestWithdrawn(id));
    }

    /**
     * Record that a payment arrived after the payment window and was refused: the order keeps its terminal status
     * and is never fulfilled, the customer is owed a refund, and reconciliation must not resurrect it. Idempotent —
     * a redelivered late payment re-stamps nothing and raises no second alert. Raises
     * {@link OrderEvent.LatePaymentRefused}.
     */
    public void refuseLatePayment(Instant now) {
        if (latePaymentRefusedAt != null) {
            return;
        }
        this.latePaymentRefusedAt = now;
        registerEvent(new OrderEvent.LatePaymentRefused(id, paymentIntentRef));
    }

    /**
     * Record that the approaching-deadline reminder went out (§6.5): still CONFIRMATION_REQUESTED, still
     * inside the answer window, not reminded before — stamp the marker and raise
     * {@link OrderEvent.ConfirmationDeadlineApproaching}. A guarded no-op otherwise ({@code refuseLatePayment}
     * pattern): the cron re-scans every tick, and an answered, expired or already-reminded request must cost
     * nothing on re-encounter.
     */
    public void remindDeadlineApproaching(Instant now) {
        if (status != OrderStatus.CONFIRMATION_REQUESTED || !isValid(now) || deadlineReminderSentAt != null) {
            return;
        }
        this.deadlineReminderSentAt = now;
        registerEvent(new OrderEvent.ConfirmationDeadlineApproaching(id));
    }

    // ── accessors ────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public String reference() {
        return reference;
    }

    /** When a late payment was refused on this order, or null — see {@link #refuseLatePayment()}. */
    public Instant latePaymentRefusedAt() {
        return latePaymentRefusedAt;
    }

    /** When the approaching-deadline reminder went out, or null — see {@link #remindDeadlineApproaching}. */
    public Instant deadlineReminderSentAt() {
        return deadlineReminderSentAt;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public OrderStatus status() {
        return status;
    }

    public Instant validUntil() {
        return validUntil;
    }

    public Instant payUntil() {
        return payUntil;
    }

    /** Whether this order must be supplier-confirmed before payment (a whole-order fact, set at creation). */
    public boolean confirmationRequired() {
        return confirmationRequired;
    }

    /** The supplier's answer deadline, or null off the request branch. */
    public Instant answerUntil() {
        return answerUntil;
    }

    /** The customer's pay-after-yes deadline, or null before the supplier's yes. */
    public Instant confirmedUntil() {
        return confirmedUntil;
    }

    /** When the request was submitted, or null. */
    public Instant requestedAt() {
        return requestedAt;
    }

    /** When the supplier's answer was recorded, or null while unanswered. */
    public Instant answeredAt() {
        return answeredAt;
    }

    /** Who recorded the answer, or null. */
    public String answeredBy() {
        return answeredBy;
    }

    /** The note recorded with the answer, or null. */
    public String answerNote() {
        return answerNote;
    }

    public Currency paymentCurrency() {
        return paymentCurrency;
    }

    public UUID promoCodeId() {
        return promoCodeId;
    }

    /** The applied code as typed, or null — the handle payment initiation re-resolves the discount with. */
    public String promoCode() {
        return promoCode;
    }

    public Integer promoPercentage() {
        return promoPercentage;
    }

    public BigDecimal discountTotal() {
        return discountTotal;
    }

    public BigDecimal chargeTotal() {
        return chargeTotal;
    }

    public String paymentIntentRef() {
        return paymentIntentRef;
    }

    /** The stored processor fee (zero when none was recorded), in the fee currency or {@link #paymentCurrency}. */
    public Money processorFee() {
        if (processorFee == null) {
            return Money.of(BigDecimal.ZERO, paymentCurrency);
        }
        return Money.of(processorFee, processorFeeCurrency == null ? paymentCurrency : processorFeeCurrency);
    }

    /** The purchased items (read-only view). */
    public List<OrderItem> items() {
        return List.copyOf(items);
    }

    /** Whether every item's booking fields are complete — the step-2 → payment gate. */
    public boolean allItemsBookingComplete() {
        return items.stream().allMatch(OrderItem::bookingComplete);
    }

    /**
     * Split this order across its items for booking: apportion the frozen {@link #discountTotal} and the processor
     * {@code feeTotal} over {@code lineGrossInPaymentCurrency} (each item's gross already converted to
     * {@link #paymentCurrency}, in item order) by gross share. Returns the per-line {@code sales}/{@code netSales}
     * used to freeze each booking's financials — pure math delegated to {@link PaymentSettlement}.
     */
    public PaymentSettlement settle(BigDecimal feeTotal, List<BigDecimal> lineGrossInPaymentCurrency) {
        return PaymentSettlement.apportion(paymentCurrency, lineGrossInPaymentCurrency, discountTotal,
                creditUsed().amount(), feeTotal);
    }

    /**
     * The FX snapshot taken at {@link #freezeForPayment} — never null, empty for orders frozen before the snapshot
     * existed. Callers settle from it when it {@link FrozenLineGross#covers covers} every item, and only fall back
     * to re-converting when it does not.
     */
    public FrozenLineGross frozenLineGross() {
        return frozenLineGross == null ? FrozenLineGross.empty() : frozenLineGross;
    }
}
