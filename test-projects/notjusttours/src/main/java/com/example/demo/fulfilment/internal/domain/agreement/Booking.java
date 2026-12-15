package com.example.demo.fulfilment.internal.domain.agreement;

import com.example.demo.fulfilment.internal.domain.money.MoneyAdjustment;
import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.CostChange;
import com.example.demo.fulfilment.internal.domain.money.CreditFunding;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.SalesChange;
import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * The parent of everything — one paid purchase by one customer, under one reference. Abstract: a booking never
 * exists on its own, only as one of its kinds ({@code excursion}, {@code transfer}, {@code safari}).
 *
 * <p>One table for every kind ({@code SINGLE_TABLE}, {@code kind} discriminator): the kinds add no scalar
 * columns of their own — their difference is which child table hangs off them — and the globally unique
 * {@code BKG-} reference wants a single constraint.
 */
@Entity(name = "FulfilmentBooking")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "kind", discriminatorType = DiscriminatorType.STRING, length = 32)
@Table(name = "fulfilment_bookings", indexes = {
        @Index(name = "ux_fulf_bookings_reference", columnList = "reference", unique = true),
        @Index(name = "idx_fulf_bookings_owner", columnList = "owner_id"),
        @Index(name = "idx_fulf_bookings_status", columnList = "status")})
public abstract class Booking extends AbstractAggregateRoot<Booking> {

    // ── state ────────────────────────────────────────────────────────────────────────────────

    /** The internal identity — what everything else points at; never shown outside the system. */
    @Id
    @Column(name = "id", nullable = false)
    UUID id;

    /** Guards concurrent edits — two operators changing the same booking at once. */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** The reference this booking is known by outside the system ({@code BKG-XXXXXX}). */
    @Embedded
    BookingReference reference;

    /** The customer the booking belongs to. */
    @Column(name = "owner_id", nullable = false)
    UUID ownerId;

    /**
     * Whether the purchase still exists — {@code LIVE} / {@code CANCELLED}.
     *
     * <p>Separate from {@link #state} because they answer different questions: this one says whether the
     * customer still has what they bought, that one says how the work on it stands. The two move
     * independently — cancelling does NOT close the booking, because a called-off booking still has work on
     * it: a refund to pay, a supplier to tell, a voucher to withdraw.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "agreement_status", nullable = false, length = 32)
    AgreementStatus agreementStatus;

    /** How the work on it stands — {@code OPEN} / {@code CLOSED} / {@code BLOCKED}. */
    @Embedded
    BookingState state;

    /** What the customer pays across the whole booking, as things stand. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "net_sales_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "net_sales_eur", precision = 19, scale = 4))
    Sales totalSales;

    /**
     * How the customer funded it — frozen at payment, never restated. Decides where a refund lands.
     *
     * <p>{@code null} on bookings minted before it existed, which read as wholly card-paid. That is the old
     * behaviour, and it drains as those bookings complete.
     */
    @Embedded
    CreditFunding creditFunding;

    /** What the suppliers are owed across the whole booking, as things stand. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "cost_amount", precision = 19, scale = 4))
    Cost totalCost;

    /** Every figure {@link #totalSales} has been, oldest first. */
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "booking_id", nullable = false)
    @OrderBy("at ASC")
    List<SalesChange> salesHistory;

    /** Every figure {@link #totalCost} has been, oldest first. */
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "booking_id", nullable = false)
    @OrderBy("at ASC")
    List<CostChange> costHistory;

    /** What actually passed between us and the customer — charges and refunds. */
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "booking_id", nullable = false)
    List<Payment> payments;

    /**
     * The order that bought it. One booking comes from exactly one order item, and this is that order.
     *
     * <p>Added so a refund can find the money. The credit that part-paid for a booking is recorded against
     * the <em>order</em> — bookings do not exist yet when the payment lands — so without this, a cancellation
     * could say how much of the refund was credit but not which lots to put it back on.
     *
     * <p>Null on bookings minted before it existed and on any the backfill could not reach; those reverse as
     * they always did, by minting a fresh lot.
     */
    @Column(name = "order_id")
    UUID orderId;

    /** The order's public reference ({@code ORD-XXXXXX}) — what the Stripe transaction is described under. */
    @Column(name = "order_reference", length = 32)
    String orderReference;

    /** The cart line this booking was minted from — the same id the trips/rides beneath it carry. */
    @Column(name = "order_item_id")
    UUID orderItemId;

    /** When the booking was created. */
    @Column(name = "created_at")
    Instant createdAt;

    /** When it was last touched. */
    @Column(name = "updated_at")
    Instant updatedAt;

    // ── Getters ─────────────────────────────────────────────────────────────────────────

    protected UUID bookingId() {
        return id;
    }

    /** The reference as the world knows it — for events and the read surface. */
    public String referenceValue() {
        return reference == null ? null : reference.value();
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────
    // What the query side may ask of any booking, whichever kind. Reads only — every field stays
    // this class's to move, and nothing operational or cost-side is exposed beyond what a view
    // legitimately renders (payments are the customer's own money movements, not the supplier's).

    /** Whether this booking belongs to {@code customerId} — the owner-scoping every customer read applies. */
    public boolean isOwnedBy(UUID customerId) {
        return ownerId != null && ownerId.equals(customerId);
    }

    /** When the booking was created. */
    public Instant createdAt() {
        return createdAt;
    }

    /** Every money movement between us and the customer, oldest order preserved — unmodifiable. */
    public List<Payment> payments() {
        return payments == null ? List.of() : List.copyOf(payments);
    }

    /**
     * Whether operational changes would be accepted right now — the non-throwing twin of
     * {@link #requireOperationalChangesAllowed}, for a read side that must say what a write would do
     * without provoking the refusal.
     */
    public boolean operationalChangesAllowed() {
        return state == null
                || !(state.is(BookingState.Status.CLOSED) || state.is(BookingState.Status.BLOCKED));
    }

    // ── the admin read surface ───────────────────────────────────────────────────────────────
    // What the operator's screen renders about any booking — both axes with their full stamps, both
    // sides of the money, and the order identity. Reads only; the customer view keeps its narrower
    // surface above and must never grow into this one.

    /** The internal identity — what finance rows and events point at. */
    public UUID id() {
        return id;
    }

    /** The customer the booking belongs to. */
    public UUID ownerId() {
        return ownerId;
    }

    /** Whether the purchase still exists — the agreement axis. */
    public AgreementStatus agreementStatus() {
        return agreementStatus;
    }

    /** How the work on it stands, with the full stamp of how it got there. */
    public BookingState state() {
        return state;
    }

    /** What the customer pays across the whole booking, as things stand. */
    public Sales totalSales() {
        return totalSales;
    }

    /** What the suppliers are owed across the whole booking, as things stand. */
    public Cost totalCost() {
        return totalCost;
    }

    /** How the customer funded it — {@code null} on bookings minted before it was recorded. */
    public CreditFunding creditFunding() {
        return creditFunding;
    }

    /** Every figure {@link #totalSales} has been, oldest first — unmodifiable. */
    public List<SalesChange> salesHistory() {
        return salesHistory == null ? List.of() : List.copyOf(salesHistory);
    }

    /** Every figure {@link #totalCost} has been, oldest first — unmodifiable. */
    public List<CostChange> costHistory() {
        return costHistory == null ? List.of() : List.copyOf(costHistory);
    }

    /** The order's public reference ({@code ORD-XXXXXX}). */
    public String orderReference() {
        return orderReference;
    }

    /** The cart line this booking was minted from. */
    public UUID orderItemId() {
        return orderItemId;
    }

    /** When it was last touched. */
    public Instant updatedAt() {
        return updatedAt;
    }


    // ── construction ─────────────────────────────────────────────────────────────────────────


    /**
     * Announce this booking's birth — called once by the minting factory with what only it knows (the order,
     * the settled money, the per-service cost lines); the identity comes from the booking itself. Registered
     * here so publication rides the same save as everything else.
     */
    public void announceCreated(UUID orderId, String kind, Money sales, Money netSales, Money creditApplied,
                                String paymentId, List<FulfilmentEvent.CostLine> costs) {
        registerEvent(new FulfilmentEvent.BookingCreated(referenceValue(), bookingId(), orderId, orderReference,
                orderItemId, ownerId, kind,
                sales, netSales, totalSales == null ? null : totalSales.netAmountEur(),
                creditApplied, paymentId, createdAt, costs));
    }

    /**
     * Announce that the booking is finished with and its money is final — the handover to accounting.
     *
     * <p>Called by each kind from its own {@code close}, because only the kind knows what sits beneath it and
     * therefore what the cost lines are. The money on the booking is read here, at the moment of closing, and
     * travels with the event: a handler that fetched it later could be reading a booking that has since been
     * reopened and closed again at different figures.
     */
    protected void announceClosed(String kind, List<FulfilmentEvent.CostLine> costs, Instant at, UUID by) {
        registerEvent(new FulfilmentEvent.BookingClosed(referenceValue(), bookingId(), orderId, orderReference,
                orderItemId, chargePaymentId(), ownerId, kind,
                totalSalesMoney(), totalNetSalesMoney(), totalSales == null ? null : totalSales.netAmountEur(),
                creditPaid(), costs, at, by));
    }

    /** The processor payment that settled this booking — the {@code CHARGE} entry's id, null where none is. */
    private String chargePaymentId() {
        if (payments == null) {
            return null;
        }
        return payments.stream()
                .filter(payment -> payment.kind() == Payment.Kind.CHARGE)
                .map(Payment::paymentId)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    /**
     * Announce the booking went back into play from {@code CLOSED} — the mirror of {@link #announceClosed}:
     * the figures that event carried are no longer final, and accounting withdraws what it derived from them.
     * Called by each kind from its own {@code open}, under the same actually-moved guard.
     */
    protected void announceReopened(Instant at, UUID by) {
        registerEvent(new FulfilmentEvent.BookingReopened(referenceValue(), bookingId(), at, by));
    }

    /**
     * Announce the permanent freeze — called by each kind from its own {@code block}, under the same
     * actually-moved guard as {@link #announceClosed}: an already-blocked booking re-blocked announces
     * nothing, so the terminal fact fires at most once.
     */
    protected void announceBlocked(Instant at, UUID by) {
        registerEvent(new FulfilmentEvent.BookingBlocked(referenceValue(), bookingId(), at, by));
    }

    /** What the customer pays across the booking, as it finally stands. */
    private Money totalSalesMoney() {
        return totalSales == null ? null : totalSales.money();
    }

    /** The same, net of the processor's cut — {@code null} where none was ever recorded. */
    private Money totalNetSalesMoney() {
        Money gross = totalSalesMoney();
        if (gross == null || totalSales.netAmount() == null) {
            return null;
        }
        return Money.of(totalSales.netAmount(), gross.currency());
    }

    /** How much of it the customer settled with store credit — zero where they paid entirely by card. */
    private Money creditPaid() {
        Money paid = creditFunding == null ? null : creditFunding.creditPaid();
        Money gross = totalSalesMoney();
        if (paid != null) {
            return paid;
        }
        return gross == null ? null : Money.zero(gross.currency());
    }


    // ── events ───────────────────────────────────────────────────────────────────────────────

    /**
     * Queue {@code events} to go out when this booking is next saved — what a kind calls after it has worked
     * out what happened, rather than announcing one fact at a time.
     *
     * <p><strong>Nothing is published here.</strong> The name says publish because that is the intent, but the
     * events only sit on this instance until the aggregate goes back through
     * {@code BookingRepository.save(...)}: {@code AbstractAggregateRoot} exposes them via {@code @DomainEvents},
     * and it is Spring Data's repository proxy that drains the queue. A booking mutated and left to a
     * dirty-check flush — or written with {@code EntityManager.persist} — publishes nothing at all, silently.
     * They are cleared once published, so a second save does not fire them again.
     *
     * <p>Typed {@code List<?>} because there is nothing narrower to say: {@code TripEvent} and
     * {@code RideEvent} share no supertype, so no bound accepts both. That means the compiler will not stop a
     * caller passing something that is not an event — a real cost of taking them as a list, and the reason the
     * kinds should build the list from their own event type rather than accumulating into an untyped one.
     */
    public void publish(List<?> events) {
        if (events == null) {
            return;
        }
        events.forEach(this::registerEvent);
    }

    // ── kind ─────────────────────────────────────────────────────────────────────────────────

    /**
     * Which kind of booking this is.
     *
     * <p>Abstract and answered by a constant rather than read off a mapped column: the {@code kind} column is
     * the discriminator, and mapping it a second time as a field would give JPA two owners for one value. Each
     * kind simply states what it already declares in its {@code @DiscriminatorValue}.
     *
     * <p>Not {@code getClass()} either — that would hand callers a Hibernate proxy's class on a lazily loaded
     * booking, which is a subclass of the one they expect and matches nothing.
     */
    public abstract BookingKind kind();


    // ── status ───────────────────────────────────────────────────────────────────────────────

    /**
     * Put the booking back into play — the way out of {@code CLOSED}, and of nothing else: {@code BLOCKED}
     * is terminal and refuses this like every other move.
     *
     * <p>Undoes nothing it finds: it only says the booking may be worked on again.
     *
     * <p>Says nothing about {@link #agreementStatus}: reopening a CANCELLED booking reopens the work, never
     * the agreement. Whether that combination should be refused outright is still to be decided.
     */
    public abstract void open(Instant at, UUID operatorId);

    /**
     * Close the booking — everything beneath it ran its course.
     *
     * <p>An observation rather than a decision: it should hold only when nothing under the booking is still
     * open — and what "beneath" means is the kind's own business, which is why each answers this for itself.
     * An excursion has one trip whose life is the booking's; a transfer has rides that settle one at a time.
     */
    public abstract void close(Instant at, UUID operatorId);

    /**
     * Freeze the booking by hand.
     *
     * <p>Says nothing about what happened to the services beneath — a decision about the booking, taken for a
     * reason outside it, and {@link #open} reverses it exactly.
     */
    public abstract void block(Instant at, UUID operatorId);

    /**
     * Freeze the booking because its supplier money is about to move — finance's entry, via the module's
     * public gateway.
     *
     * <p>Stricter than {@link #block}: a hand freeze is allowed from {@code OPEN} too (disputes happen on
     * live bookings), but paying suppliers demands the figures be FINAL, and only {@code CLOSED} says that.
     * Already {@code BLOCKED} is a no-op — the freeze the caller wants already holds.
     */
    public void blockForPayment(Instant at, UUID operatorId) {
        if (isIn(BookingState.Status.BLOCKED)) {
            return;
        }
        if (!isIn(BookingState.Status.CLOSED)) {
            throw new BookingException.StatusChangeNotAllowed(referenceValue(), status(),
                    BookingState.Status.BLOCKED,
                    "only a CLOSED booking can be frozen for payment — its figures must be final first");
        }
        block(at, operatorId);
    }

    /**
     * Do something to what sits beneath this booking — abstract because only the kind knows what that is, and
     * on a transfer, which of several.
     *
     * <p>The single entry point for every operational change. See each kind's implementation for why apply and
     * announce cannot be separated.
     */
    public abstract OperationOutcome operate(java.util.UUID serviceId, ServiceOperation op);


    /**
     * Carry a service's money change up to the booking's own totals and histories.
     *
     * <p>Here, and not on the service, because these are the booking's fields: {@link #totalSales} is what the
     * customer pays across <em>everything</em> beneath it, and {@link #salesHistory} is the record of every
     * figure it has been. A service cannot maintain either — a transfer booking has several services, each in
     * its own currency, and no one of them can see the whole.
     *
     * <p>The delta rather than the new value, for the same reason: the booking adds the change to its own
     * figure. Substituting the service's new figure would silently drop the others.
     *
     * <p>A history entry only where something moved. A null delta means that side was untouched, or moved
     * across currencies — and an entry recording a move nobody can express as a number is worse than none.
     */
    protected void absorb(AdjustmentOutcome outcome, MoneyAdjustment adjustment) {
        if (outcome.movedSales() && totalSales != null) {
            this.totalSales = totalSales.movedBy(outcome.salesDelta());
            this.salesHistory = appended(salesHistory,
                    SalesChange.of(totalSales.copy(), adjustment.reason(), adjustment.at(), adjustment.by()));
        }
        if (outcome.movedCost() && totalCost != null) {
            this.totalCost = totalCost.movedBy(outcome.costDelta());
            this.costHistory = appended(costHistory,
                    CostChange.of(totalCost.copy(), adjustment.reason(), adjustment.at(), adjustment.by()));
        }
        this.updatedAt = adjustment.at();
    }

    private static <T> java.util.List<T> appended(java.util.List<T> existing, T entry) {
        java.util.List<T> grown = existing == null ? new java.util.ArrayList<>()
                : new java.util.ArrayList<>(existing);
        grown.add(entry);
        return grown;
    }

    /**
     * Restate what one service beneath this booking is worth — the money twin of {@link #operate}.
     *
     * <p>Abstract for the same reason, and the same single-entry-point rule applies: nothing reaches a trip or
     * a ride to change its money directly, because only this path also moves the totals and appends the
     * history, and a service whose figure moved while the booking's did not is a booking that no longer adds up.
     */
    public abstract AdjustmentOutcome adjust(java.util.UUID serviceId, MoneyAdjustment adjustment);

    // ── cancellation ─────────────────────────────────────────────────────────────────────────

    /**
     * Call the whole purchase off.
     *
     * <p>Abstract because only the kind knows what sits beneath it and how it comes apart — an excursion
     * booking has one trip whose life is the booking's own, a transfer booking has several rides that each
     * settle with their own company. What the two share is the effect on the parent: {@link #agreementStatus}
     * becomes {@code CANCELLED}, and {@link #state} is deliberately left alone — a called-off booking usually
     * still has work on it.
     *
     * <p>Terminal. Reopening a cancelled booking does not bring the agreement back.
     *
     * <p>{@code now} is separate from {@code request.at()} on purpose: the request's moment is when the
     * cancellation is recorded as having happened, while {@code now} is what the frozen policy's deadlines are
     * measured against. They are the same in ordinary use and must not be for a back-dated correction.
     */
    public abstract void cancel(LocalDateTime now, CancellationRequest request);

    /**
     * Record that the agreement is off.
     *
     * <p>Moves {@link #agreementStatus} and <strong>nothing else</strong>. {@link #state} is left exactly
     * where it was: the two axes answer different questions, and a cancelled booking can still have work
     * outstanding on it — a refund to pay out, a supplier to tell, a voucher to withdraw. Closing it here
     * would say that work was done.
     *
     * <p>{@code protected} rather than left to each kind: the fields are package-private to this package, so a
     * kind in {@code .excursion} or {@code .transfer} cannot reach them at all.
     */
    protected void markCancelled() {
        this.agreementStatus = AgreementStatus.CANCELLED;
    }

    /**
     * Refuse anything operational while the booking is {@code CLOSED} or {@code BLOCKED}.
     *
     * <p>Here rather than in each kind because it asks nothing about what sits beneath the booking — and
     * because both kinds forgetting it would fail the same way, silently.
     */
    protected void requireOperationalChangesAllowed() {
        if (state != null
                && (state.is(BookingState.Status.CLOSED) || state.is(BookingState.Status.BLOCKED))) {
            throw new BookingException.OperationalChangesNotAllowed(referenceValue(), state.status());
        }
    }

    /**
     * Whether the work stands at {@code status}.
     *
     * <p>The kinds live in their own packages and {@link #state} is package-private to this one, so this is
     * the only way they can read it — and reading is all they may do: the field stays the parent's to move.
     */
    protected boolean isIn(BookingState.Status status) {
        return state != null && state.is(status);
    }

    /**
     * Move the work to {@code to}, or refuse.
     *
     * <p>The only writer of {@link #state}, and the reason the kinds do not need to see the field: they are in
     * their own packages and could not reach it anyway. What each kind decides is <em>whether</em> a move is
     * warranted by what sits beneath it; whether the move is legal at all is {@link BookingState}'s table, and
     * it is consulted here so neither kind can disagree with the other about the shape of the machine.
     *
     * <p>Already there is a no-op, not a refusal: asking twice is a caller whose question has been answered.
     *
     * <p>{@code BLOCKED} refuses every move — it is terminal (see {@link BookingState#canMoveTo}): money was
     * paid against these figures, and no hand changes them again.
     */
    protected void moveWorkTo(BookingState.Status to, Instant at, String note, UUID by) {
        if (state != null && state.is(to)) {
            return;
        }
        if (state == null) {
            this.state = BookingState.of(to, at, note, by);
            return;
        }
        this.state = state.moveTo(to, at, note, by).orElseThrow(() ->
                new BookingException.StatusChangeNotAllowed(referenceValue(), status(), to,
                        "no step leads there from " + status()));
    }

    /** Where the work stands, for a kind that has to say so in a refusal. */
    protected BookingState.Status status() {
        return state == null ? null : state.status();
    }

    /**
     * Whether the agreement is already off — the guard that makes cancelling twice a no-op, not an error.
     * Public because it is also the read side's one question about the agreement axis: whether the customer
     * still has what they bought.
     */
    public boolean isCancelled() {
        return agreementStatus == AgreementStatus.CANCELLED;
    }

    /**
     * How much of {@code owed} the customer originally paid in store credit, rather than by card.
     *
     * <p>The proportion the booking was funded at, applied to the debt — see {@link CreditFunding}. It does
     * not reduce what is owed; it says where the money goes back to, which is the difference between
     * returning a gift as a gift and turning it into cash the customer can demand.
     */
    protected Money creditShareOf(Money owed) {
        return creditFunding == null ? Money.zero(owed.currency()) : creditFunding.shareOf(owed);
    }

    /** The order that bought it — how a refund finds the credit that paid for it. May be {@code null}. */
    public UUID orderId() {
        return orderId;
    }

    /** The customer this booking belongs to — for the events a kind raises about it. */
    protected UUID owner() {
        return ownerId;
    }
}
