package com.example.demo.credit.internal.domain;

import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Currency;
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
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One lot of credit — a spendable unit of money, in one currency, from one source.
 *
 * <p><strong>A lot is never partly spent.</strong> Spending part of one splits it: this lot becomes
 * {@link LotState#SUPERSEDED} for the amount taken, and the untouched remainder is minted as a new lot which
 * this one names as its {@link #supersededBy follower}. So the amount on a row is always either wholly
 * available or wholly settled, and "what can this customer spend" is a sum over {@code OPEN} rows rather than
 * an arithmetic over every movement that ever touched them.
 *
 * <h2>Three links, and each has exactly one job</h2>
 *
 * <table border="1">
 *   <caption>How lots relate</caption>
 *   <tr><th>field</th><th>meaning</th></tr>
 *   <tr><td>{@link #supersededBy}</td><td>the remainder minted when this lot was split. Null unless
 *       {@code SUPERSEDED}. <strong>One per lot, forward.</strong></td></tr>
 *   <tr><td>{@link #derivedFrom}</td><td>this lot's parent. Set on any lot minted from another — a remainder
 *       <em>or</em> a reversal. Many-to-one, so a parent may have several children.</td></tr>
 *   <tr><td>{@link #originLotId}</td><td>the first lot in the chain, copied down and never recomputed.</td></tr>
 * </table>
 *
 * <p>Two pointers rather than one, because a reversal forks the chain. When a spend is undone, the money goes
 * back as a new lot whose parent is the spent one — but that lot was already superseded by its remainder, and
 * {@code supersededBy} holds one value. {@code derivedFrom} carries the fork; {@code supersededBy} stays the
 * simple "what continued the balance" link.
 *
 * <p><strong>{@code originLotId} is what keeps reporting honest.</strong> A remainder is not a grant — nobody
 * gave the customer that money, it is what was left of money they were already given. So every query that
 * means "how much have we granted?" must read {@code WHERE derived_from IS NULL}. This is the standing cost of
 * splitting, and it is written here so the first report built on these tables does not double-count.
 *
 * <h2>What is immutable</h2>
 *
 * Everything except {@link #state} and {@link #supersededBy}. The amount never changes, the source never
 * changes, and a remainder <strong>inherits its parent's nature</strong> — money that was the customer's own
 * does not become a gift by being spent in two halves.
 *
 * <p>Note what is <em>not</em> stored: whether the lot is refundable. That is
 * {@link GrantSource#refundable()}, derived. Two fields would be two facts that can disagree.
 */
@Entity
@Table(name = "customer_credit_lots", indexes = {
        @Index(name = "idx_credit_lots_account", columnList = "account_id"),
        @Index(name = "idx_credit_lots_state", columnList = "account_id, state"),
        @Index(name = "idx_credit_lots_origin", columnList = "origin_lot_id"),
        @Index(name = "idx_credit_lots_booking", columnList = "booking_reference")})
public class CreditLot {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /**
     * The account this belongs to — the aggregate root that is the only way in.
     *
     * <p>Read-only: the account's {@code @JoinColumn} owns {@code account_id}, and two properties writing one
     * column is a mapping Hibernate refuses outright. Kept as a field anyway because a lot needs to know its
     * own account to mint a remainder, and reaching back up through the aggregate to ask would be worse.
     */
    @Column(name = "account_id", nullable = false, insertable = false, updatable = false)
    private UUID accountId;

    /**
     * What this lot is worth, in its own currency. Never changes: a split mints a new lot rather than
     * lowering this one.
     */
    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "amount", nullable = false,
            precision = 19, scale = 4))
    @AttributeOverride(name = "currency", column = @Column(name = "currency", nullable = false, length = 3))
    private Money amount;

    /** Where it came from — and therefore whether it expires and whether it can be cashed out. */
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 32)
    private GrantSource source;

    /** The booking whose cancellation produced it — {@code null} on a goodwill gift. */
    @Column(name = "booking_reference", length = 64)
    private String bookingReference;

    /**
     * When it lapses — {@code null} means never.
     *
     * <p>Set only for {@link GrantSource#GOODWILL}, computed from config at the moment of granting and then
     * fixed. Changing the config later must not restate credit a customer already holds.
     *
     * <p>A cancellation refund is always {@code null}: it is the customer's own money coming back, and
     * expiring it would be keeping what they paid us.
     */
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "granted_by")
    private UUID grantedBy;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 32)
    private LotState state;

    /**
     * How much of this lot is promised to checkouts that have not finished — always {@code <= amount}.
     *
     * <p>Kept here rather than derived from the movement log so the spendable balance stays a sum over the
     * lots already loaded. The log is unbounded; loading it to answer "what can this customer spend" would be
     * a table scan on every page render.
     *
     * <p>One lot can back holds for <em>several</em> orders at once, so this is a total. Which order holds
     * what lives in the movements, and the use case reads them back when a hold is released or spent — that
     * is the one place the log is authoritative rather than merely evidential.
     */
    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "held_amount", nullable = false,
            precision = 19, scale = 4))
    @AttributeOverride(name = "currency", column = @Column(name = "held_currency", nullable = false, length = 3))
    private Money held;

    /** The remainder this lot was split into. Null unless {@link LotState#SUPERSEDED}. */
    @Column(name = "superseded_by")
    private UUID supersededBy;

    /** The lot this one was minted from — a remainder's parent, or a reversal's. Null on an original grant. */
    @Column(name = "derived_from")
    private UUID derivedFrom;

    /** The original grant at the head of this chain. Equals {@link #id} on an original grant. */
    @Column(name = "origin_lot_id", nullable = false)
    private UUID originLotId;

    protected CreditLot() {
    }

    private CreditLot(UUID id, UUID accountId, Money amount, GrantSource source, String bookingReference,
            Instant expiresAt, UUID grantedBy, Instant grantedAt, UUID derivedFrom, UUID originLotId) {
        this.id = Objects.requireNonNull(id, "a lot needs an id");
        this.accountId = Objects.requireNonNull(accountId, "a lot belongs to an account");
        this.amount = requireSpendable(amount);
        this.source = Objects.requireNonNull(source, "a lot needs a source");
        this.bookingReference = bookingReference;
        this.expiresAt = expiresAt;
        this.grantedBy = grantedBy;
        this.grantedAt = Objects.requireNonNull(grantedAt, "a lot needs a moment");
        this.state = LotState.OPEN;
        this.held = Money.zero(this.amount.currency());
        this.derivedFrom = derivedFrom;
        this.originLotId = Objects.requireNonNull(originLotId, "a lot needs an origin");
    }

    // ── minting ──────────────────────────────────────────────────────────────────────────────

    /**
     * Money in — a new chain begins.
     *
     * <p>{@code expiresAt} must be present for goodwill and absent for a cancellation refund; anything else is
     * a caller that has not understood what it is granting, and is refused rather than quietly corrected.
     */
    public static CreditLot granted(UUID accountId, Money amount, GrantSource source, String bookingReference,
            Instant expiresAt, UUID grantedBy, Instant grantedAt) {
        requireExpiryMatchesSource(source, expiresAt);
        UUID id = Ids.newId();
        return new CreditLot(id, accountId, amount, source, bookingReference, expiresAt, grantedBy, grantedAt,
                null, id);
    }

    /**
     * The remainder left when this lot was partly spent.
     *
     * <p><strong>The only place a remainder is minted.</strong> It inherits everything about its parent's
     * nature — source, booking, expiry, chain — because it <em>is</em> the same money, merely what was left of
     * it. Copying by hand anywhere else is how a gift quietly becomes refundable cash.
     */
    private CreditLot remainderOf(Money remaining, Instant at) {
        return new CreditLot(Ids.newId(), accountId, remaining, source, bookingReference, expiresAt,
                grantedBy, at, id, originLotId);
    }

    /**
     * Money coming back because a spend was undone.
     *
     * <p>Minted rather than restored: this lot is already {@code SUPERSEDED} or {@code SPENT}, and a settled
     * row is never reopened. The new lot keeps the parent's source — so reversing a spend that drew on
     * goodwill produces goodwill, still non-refundable. Getting that wrong would turn money that could only
     * ever be spent into money the customer can demand in cash.
     *
     * <p>The expiry is the caller's, not the parent's: reversing into a lot whose date has already passed
     * would hand back money that lapses the same day. See {@code CustomerCreditAccount.reverseSpend}.
     */
    CreditLot reversalOf(Money returned, Instant expiry, Instant at) {
        return new CreditLot(Ids.newId(), accountId, returned, source, bookingReference, expiry,
                grantedBy, at, id, originLotId);
    }

    // ── spending ─────────────────────────────────────────────────────────────────────────────

    /**
     * Take {@code taken} out of this lot.
     *
     * <p>Taking all of it settles the lot as {@link LotState#SPENT} and returns nothing. Taking part of it
     * settles this lot as {@link LotState#SUPERSEDED} and returns the remainder, which the caller adds to the
     * account — the split you can read in the chain.
     *
     * @return the remainder lot, or empty when the lot was spent exactly
     */
    /**
     * Promise {@code claimed} of this lot to a checkout.
     *
     * <p>Does not split and does not change the state: a hold is a claim that may never be honoured, and an
     * abandoned checkout must leave nothing behind.
     */
    void hold(Money claimed) {
        requireOpen();
        requireSameCurrency(claimed);
        Money wouldBe = held.add(claimed);
        if (wouldBe.compareTo(amount) > 0) {
            throw new CreditException.LotOverdrawn(id, free(), claimed);
        }
        this.held = wouldBe;
    }

    /** Give a promise back — the checkout died, or is about to become a spend. */
    void unhold(Money claimed) {
        requireSameCurrency(claimed);
        if (claimed.compareTo(held) > 0) {
            throw new CreditException.LotOverdrawn(id, held, claimed);
        }
        this.held = held.subtract(claimed);
    }

    java.util.Optional<CreditLot> take(Money taken, Instant at) {
        return take(taken, at, LotState.SPENT);
    }

    /**
     * As {@link #take}, but the fully-consumed lot ends in {@code consumedState} — {@code SPENT} for a
     * checkout, {@code REFUNDED_OUT} for a settled payout request. The split mechanics are identical; only
     * what the ledger says happened to the money differs.
     */
    java.util.Optional<CreditLot> take(Money taken, Instant at, LotState consumedState) {
        requireOpen();
        requireSameCurrency(taken);
        if (taken.compareTo(amount) > 0) {
            throw new CreditException.LotOverdrawn(id, amount, taken);
        }
        if (taken.compareTo(amount) == 0) {
            this.state = consumedState;
            return java.util.Optional.empty();
        }
        CreditLot remainder = remainderOf(amount.subtract(taken), at);
        remainder.held = held;   // promises made against this lot follow the money that is left
        this.state = LotState.SUPERSEDED;
        this.supersededBy = remainder.id;
        return java.util.Optional.of(remainder);
    }

    /**
     * Push the expiry out by {@code by} — the one sanctioned move against this class's documented
     * immutability, and only the account may make it (package-private, called from {@code unblock}).
     *
     * <p>The date is fixed at granting so a config change can never restate credit a customer already
     * holds. A freeze is different: <em>we</em> shut the door, the customer could not spend while it was
     * shut, and the clock ran anyway — so the clock owes them exactly that time back. Anything less
     * quietly confiscates a gift because of our own act.
     *
     * <p>A lot with no date (a cancellation refund) has nothing to move and is left alone.
     */
    void deferExpiry(java.time.Duration by) {
        if (expiresAt != null) {
            this.expiresAt = expiresAt.plus(by);
        }
    }

    /** Goodwill that lapsed. Refused for a refundable lot — that money never expires. */
    void expire() {
        requireOpen();
        if (held.isPositive()) {
            // A checkout is mid-flight against this money. Let it finish: if the order then dies, the release
            // puts the lot back and the next sweep takes it. Expiring under a live hold would strand the
            // order with money it was promised and no longer has.
            return;
        }
        if (!source.expires()) {
            throw new CreditException.NotExpirable(id, source);
        }
        this.state = LotState.EXPIRED;
    }

    /** Paid back in money. Refused for goodwill, which is spendable and nothing else. */
    void refundOut() {
        requireOpen();
        if (held.isPositive()) {
            throw new CreditException.LotOverdrawn(id, free(), held);
        }
        if (!source.refundable()) {
            throw new CreditException.NotRefundable(id, source);
        }
        this.state = LotState.REFUNDED_OUT;
    }

    // ── reads ────────────────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public Money amount() {
        return amount;
    }

    /** What is promised to unfinished checkouts. */
    public Money held() {
        return held;
    }

    /** What is actually available to spend right now — the amount less anything already promised. */
    public Money free() {
        return amount.subtract(held);
    }

    public Currency currency() {
        return amount.currency();
    }

    public GrantSource source() {
        return source;
    }

    public LotState state() {
        return state;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Instant grantedAt() {
        return grantedAt;
    }

    public String bookingReference() {
        return bookingReference;
    }

    public UUID supersededBy() {
        return supersededBy;
    }

    public UUID derivedFrom() {
        return derivedFrom;
    }

    public UUID originLotId() {
        return originLotId;
    }

    /** Whether this row is money somebody granted, as opposed to what was left of it. */
    public boolean isOriginalGrant() {
        return derivedFrom == null;
    }

    /** Whether it can be cashed out — derived from the source, never stored beside it. */
    public boolean refundable() {
        return source.refundable();
    }

    /** Whether it has lapsed by {@code now}. A lot with no expiry never has. */
    public boolean hasExpiredBy(Instant now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    /** Whether money may be taken from it at {@code now} — open, and not yet lapsed. */
    public boolean isSpendableAt(Instant now) {
        return state.isSpendable() && !hasExpiredBy(now) && free().isPositive();
    }

    // ── guards ───────────────────────────────────────────────────────────────────────────────

    private void requireOpen() {
        if (!state.isSpendable()) {
            throw new CreditException.LotNotOpen(id, state);
        }
    }

    private void requireSameCurrency(Money other) {
        if (other.currency() != amount.currency()) {
            throw new CreditException.CurrencyMismatch(id, amount.currency(), other.currency());
        }
    }

    private static Money requireSpendable(Money amount) {
        Objects.requireNonNull(amount, "a lot needs an amount");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("a lot must be worth something: " + amount);
        }
        return amount;
    }

    private static void requireExpiryMatchesSource(GrantSource source, Instant expiresAt) {
        if (source.expires() && expiresAt == null) {
            throw new IllegalArgumentException("goodwill is granted with an expiry");
        }
        if (!source.expires() && expiresAt != null) {
            throw new IllegalArgumentException(
                    source + " is the customer's own money and never expires, but an expiry was given");
        }
    }
}
