package com.example.demo.credit.internal.domain;

import com.example.demo.credit.internal.domain.capabilities.Spendable;
import com.example.demo.credit.internal.domain.capabilities.UsableCredit;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * One customer's store credit — the aggregate root, and the only way money moves.
 *
 * <p>It exists because nothing else owned the customer. Before this, a credit was itself an aggregate: grant
 * somebody three cancellation refunds and they had three aggregates with no boundary between them, so
 * "reserve up to €50 of this customer's credit" had to lock rows by hand because the model provided nothing to
 * lock. That hand-rolled lock was the account, drawn badly.
 *
 * <h2>How the money is arranged</h2>
 *
 * <ul>
 *   <li>{@link CreditLot} — a spendable unit. Never partly spent: spending part of one splits it and the
 *       remainder becomes a new lot. So the balance is a sum over open lots, not an arithmetic over history.</li>
 *   <li>{@link CreditMovement} — append-only, one row per act, with an idempotency key. It is what makes a
 *       hold expressible, what makes redelivery safe, and what can prove the lots are right.</li>
 * </ul>
 *
 * <p><strong>Movements are not mapped as a collection.</strong> They queue on a transient list and the
 * repository adapter writes them on save — the same device {@link AbstractAggregateRoot} uses for events, and
 * for the same reason: the log is unbounded, and an eager {@code @OneToMany} over it would turn every balance
 * read into a table scan. Lots are mapped and eager; they are bounded at tens per customer.
 *
 * <h2>What this class refuses to do</h2>
 *
 * It never converts a currency. Rates arrive as a {@link RateTable} the use case resolved, so a missing rate
 * is an absence — one lot skipped — rather than an exception thrown out of a customer's checkout. And it never
 * reads a clock: every command carries its own moment, so expiry and ordering can be tested.
 */
@Entity
@Table(name = "customer_credit_accounts",
        uniqueConstraints = @UniqueConstraint(name = "ux_credit_accounts_customer", columnNames = "customer_id"))
public class CustomerCreditAccount extends AbstractAggregateRoot<CustomerCreditAccount> implements Spendable {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /**
     * Guards concurrent spending. Two checkouts racing for the same last €10 must not both win, and this is
     * the boundary that makes that a lost update rather than an overdraft.
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Unique — two accounts for one customer means a balance split across both, each looking complete. */
    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private CustomerCreditAccountStatus status;

    /**
     * When the current freeze began — {@code null} while the account is usable, and on accounts frozen
     * before this column existed. It is what makes the freeze reversible in <em>time</em>, not just in
     * status: {@link #unblock} measures the frozen span against it and gives goodwill lots that time back.
     */
    @Column(name = "blocked_at")
    private Instant blockedAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "account_id", nullable = false)
    private List<CreditLot> lots = new ArrayList<>();

    /** Written by the repository on save, then cleared. See the class Javadoc. */
    @Transient
    private final List<CreditMovement> pending = new ArrayList<>();

    protected CustomerCreditAccount() {
    }

    private CustomerCreditAccount(UUID id, UUID customerId) {
        this.id = Objects.requireNonNull(id, "an account needs an id");
        this.customerId = Objects.requireNonNull(customerId, "an account belongs to a customer");
        this.status = CustomerCreditAccountStatus.USABLE;
    }

    /** Open an account for a customer who has none. Opening is free — it holds no money until granted. */
    public static CustomerCreditAccount open(UUID id, UUID customerId) {
        return new CustomerCreditAccount(id, customerId);
    }

    // ── money in ─────────────────────────────────────────────────────────────────────────────

    /**
     * Add a lot.
     *
     * <p>{@code idempotencyKey} is what makes this safe to call twice, which it will be: Modulith redelivers,
     * operators double-click, and reconciliation reruns. A key already present returns the lot that key
     * created and adds nothing.
     *
     * <p><strong>A blocked account still takes money.</strong> This used to refuse, and that was backwards: a
     * freeze is about what the customer may <em>do</em> with their money, not about whether we admit owing it.
     * Refusing meant a cancellation during a freeze threw out of an async listener, left the debt nowhere, and
     * the booking stayed cancelled — we kept both the money and the service. The block still bites where it
     * should: {@link #usableCreditAt} reads as nothing, and holding, reversing out and cashing out all refuse.
     */
    public CreditLot grant(Money amount, GrantSource source, String bookingReference, Instant expiresAt,
            String idempotencyKey, Instant at, UUID by, String reason) {
        Optional<CreditMovement> already = pendingWithKey(idempotencyKey);
        if (already.isPresent()) {
            return lotById(already.get().lotId()).orElseThrow();
        }
        CreditLot lot = CreditLot.granted(id, amount, source, bookingReference, expiresAt, by, at);
        lots.add(lot);
        record(CreditMovement.of(id, lot.id(), MovementKind.GRANT, amount, null, bookingReference,
                idempotencyKey, at, by, reason));
        return lot;
    }

    // ── holding ──────────────────────────────────────────────────────────────────────────────

    /**
     * Promise up to {@code maxNeeded} to {@code orderId}, in the checkout's currency.
     *
     * <p>Holds do not split lots. A checkout that is abandoned must leave no trace beyond a released hold, and
     * splitting on a promise would litter the chain with rows for money that was never spent.
     *
     * <p>Holding <em>less</em> than asked is a normal outcome, not a failure — the customer may simply not have
     * that much, or a lot may be in a currency no rate covers today. What comes back is what was actually
     * promised, and the caller charges the rest.
     */
    public Hold hold(UUID orderId, Money maxNeeded, RateTable rates, String idempotencyKey,
            Instant at, UUID by, String reason) {
        requireUsable();
        // Not pendingWithKey: a hold writes one movement PER LOT, each keyed with the lot appended, so the
        // bare key never matches. What makes a hold unique is the order it is for.
        boolean alreadyHolding = pending.stream()
                .anyMatch(m -> m.kind() == MovementKind.HOLD && orderId.equals(m.claimId()));
        if (alreadyHolding) {
            throw new CreditException.AlreadyHeld(orderId);
        }

        Currency checkout = rates.to();
        List<Hold.Line> lines = new ArrayList<>();
        List<Currency> skipped = new ArrayList<>();
        Money remaining = maxNeeded;

        for (CreditLot lot : spendableAt(at, checkout)) {
            if (!remaining.isPositive()) {
                break;
            }
            BigDecimal rate = rates.rateFrom(lot.currency()).orElse(null);
            if (rate == null) {
                if (!skipped.contains(lot.currency())) {
                    skipped.add(lot.currency());
                }
                continue;
            }

            // The checkout figure is the exact one and the lot figure is rounded into, never the other way
            // round. Converting each lot and summing lets the total miss what the order needed by a cent.
            Money freeInCheckout = Money.of(lot.free().amount().multiply(rate), checkout);
            Money take = freeInCheckout.compareTo(remaining) <= 0 ? freeInCheckout : remaining;
            if (!take.isPositive()) {
                continue;
            }
            Money takeInLot = Money.of(take.amount().divide(rate, lot.currency().fractionDigits(),
                    java.math.RoundingMode.HALF_UP), lot.currency());
            if (takeInLot.compareTo(lot.free()) > 0) {
                takeInLot = lot.free();
            }
            if (!takeInLot.isPositive()) {
                continue;
            }

            lot.hold(takeInLot);
            lines.add(new Hold.Line(lot.id(), takeInLot, take, rate));
            record(CreditMovement.converted(id, lot.id(), MovementKind.HOLD, takeInLot, take, rate,
                    orderId, null, idempotencyKey + ":" + lot.id(), at, by, reason));
            remaining = remaining.subtract(take);
        }

        Money total = lines.stream().map(Hold.Line::inCheckoutCurrency)
                .reduce(Money.zero(checkout), Money::add);
        return new Hold(total, List.copyOf(lines), List.copyOf(skipped));
    }

    /**
     * Promise {@code requested} to payout request {@code requestId} — the customer asked for money back and
     * the ask must make the money unspendable while an operator decides ({@code docs/actions.md}, "a payout
     * request should take a hold, exactly as a checkout does").
     *
     * <p>Three ways it differs from a checkout hold, all from the same doc. Only REFUNDABLE lots count —
     * holding goodwill would freeze money that can never be paid out, against a lot that must refuse it.
     * The allocation runs {@link AllocationPolicy#forRefund() the other way round} — oldest first, the
     * ordering read from the other end. And it is exact-or-refuse: a payout request for more than the free
     * refundable credit in its currency is refused whole ({@link CreditException.InsufficientRefundableCredit}),
     * never partially held — no FX either; the ask is settled lot-currency-for-lot-currency.
     */
    public void holdForPayout(UUID requestId, Money requested, Instant at, UUID by) {
        requireUsable();
        boolean alreadyHolding = pending.stream()
                .anyMatch(m -> m.kind() == MovementKind.HOLD && requestId.equals(m.claimId()));
        if (alreadyHolding) {
            throw new CreditException.AlreadyHeld(requestId);
        }

        List<CreditLot> refundable = lots.stream()
                .filter(lot -> lot.isSpendableAt(at))
                .filter(lot -> lot.source().refundable())
                .filter(lot -> lot.currency() == requested.currency())
                .sorted(AllocationPolicy.forRefund())
                .toList();
        Money available = refundable.stream().map(CreditLot::free)
                .reduce(Money.zero(requested.currency()), Money::add);
        if (requested.compareTo(available) > 0) {
            throw new CreditException.InsufficientRefundableCredit(requested, available);
        }

        Money remaining = requested;
        for (CreditLot lot : refundable) {
            if (!remaining.isPositive()) {
                break;
            }
            Money take = lot.free().compareTo(remaining) <= 0 ? lot.free() : remaining;
            if (!take.isPositive()) {
                continue;
            }
            lot.hold(take);
            record(CreditMovement.of(id, lot.id(), MovementKind.HOLD, take, requestId, null,
                    "PAYOUT-HOLD:" + requestId + ":" + lot.id(), at, by,
                    "payout request " + requestId));
            remaining = remaining.subtract(take);
        }
    }

    /**
     * Make a payout hold final — the operator approved and the money actually moved ({@code payoutRef} is
     * the verified refund it moved by). The {@code spend} mechanics with the payout ending: each promised
     * lot gives up what was taken (splitting where partial), and the consumed piece reads
     * {@code REFUNDED_OUT} — the ledger must say the money LEFT, not that it was spent with us.
     */
    public void settlePayout(List<CreditMovement> heldLines, String payoutRef, Instant at, UUID by) {
        requireUsable(); // a frozen account is frozen against payouts most of all
        List<CreditLot> remainders = new ArrayList<>();
        for (CreditMovement held : heldLines) {
            Optional<CreditLot> found = lotById(held.lotId());
            if (found.isEmpty()) {
                continue;
            }
            CreditLot lot = found.get();
            lot.unhold(held.amount());
            lot.take(held.amount(), at, LotState.REFUNDED_OUT).ifPresent(remainders::add);
            record(CreditMovement.of(id, lot.id(), MovementKind.REFUND_OUT, held.amount(), held.claimId(),
                    lot.bookingReference(), "PAYOUT:" + held.claimId() + ":" + lot.id(), at, by,
                    "payout request " + held.claimId() + " — paid by " + payoutRef));
        }
        lots.addAll(remainders);
    }

    /**
     * Give a hold back — the order died.
     *
     * <p>Takes the hold movements rather than re-deriving them: which lot was promised what is a fact already
     * recorded, and recomputing it from the current lots would give a different answer once the account has
     * moved on.
     */
    public void release(List<CreditMovement> heldLines, String idempotencyKey, Instant at, UUID by,
            String reason) {
        for (CreditMovement held : heldLines) {
            lotById(held.lotId()).ifPresent(lot -> {
                lot.unhold(held.amount());
                record(CreditMovement.of(id, lot.id(), MovementKind.RELEASE, held.amount(), held.claimId(),
                        null, idempotencyKey + ":" + lot.id(), at, by, reason));
            });
        }
    }

    /**
     * Make a hold final — the order was paid.
     *
     * <p>This is the one act that splits: each promised lot gives up what was taken, and whatever is left of
     * it becomes a new lot the old one names as its follower.
     */
    public void spend(List<CreditMovement> heldLines, String bookingReference, String idempotencyKey,
            Instant at, UUID by, String reason) {
        List<CreditLot> remainders = new ArrayList<>();
        for (CreditMovement held : heldLines) {
            Optional<CreditLot> found = lotById(held.lotId());
            if (found.isEmpty()) {
                continue;
            }
            CreditLot lot = found.get();
            lot.unhold(held.amount());
            lot.take(held.amount(), at).ifPresent(remainders::add);
            record(CreditMovement.converted(id, lot.id(), MovementKind.SPEND, held.amount(),
                    held.convertedAmount(), held.fxRate(), held.claimId(), bookingReference,
                    idempotencyKey + ":" + lot.id(), at, by, reason));
        }
        lots.addAll(remainders);
    }

    /**
     * Put a spend back — the booking it paid for was called off.
     *
     * <p>Mints a new lot derived from the one that was spent, keeping its source: reversing a spend that drew
     * on goodwill produces goodwill, still non-refundable. Anything else quietly turns money that could only
     * ever be spent into money the customer can demand in cash.
     *
     * <p>{@code expiryForGoodwill} is supplied rather than copied, because the parent's date may already have
     * passed — handing back money that lapses the same day would be a refund in name only.
     */
    public CreditLot reverseSpend(UUID spentLotId, Money returned, Instant expiryForGoodwill, UUID orderId,
            String bookingReference, String idempotencyKey, Instant at, UUID by, String reason) {
        // Not guarded on the account status, for the same reason a grant is not: this is money coming back to
        // a customer who is owed it. The freeze stops them spending it, which it still does.
        Optional<CreditMovement> already = pendingWithKey(idempotencyKey);
        if (already.isPresent()) {
            return lotById(already.get().lotId()).orElseThrow();
        }
        CreditLot spent = lotById(spentLotId)
                .orElseThrow(() -> new IllegalArgumentException("no lot " + spentLotId + " on this account"));
        if (returned.compareTo(spent.amount()) > 0) {
            // A lot cannot give back more than it was ever worth. How much of it was actually spent — and how
            // much of that has already come back — is in the log, and the use case caps against it; this is
            // the bound the aggregate can enforce alone, and it catches an apportionment that has gone wrong.
            throw new CreditException.LotOverdrawn(spentLotId, spent.amount(), returned);
        }
        Instant expiry = spent.source().expires() ? expiryForGoodwill : null;
        CreditLot restored = spent.reversalOf(returned, expiry, at);
        lots.add(restored);
        // Recorded against the lot that GAVE the money, not the one minted to hold it. The new lot's parentage
        // is already on its own row (derivedFrom); what the log has to answer is "how much of this lot's spend
        // has been put back", which is the guard against reversing the same spend twice from two directions.
        record(CreditMovement.of(id, spent.id(), MovementKind.REVERSAL, returned, orderId, bookingReference,
                idempotencyKey, at, by, reason));
        return restored;
    }

    // ── lapsing and paying out ───────────────────────────────────────────────────────────────

    /** Lapse every goodwill lot whose date has passed. A held lot is left for the next sweep. */
    public void expireLotsAt(Instant now, UUID by) {
        for (CreditLot lot : List.copyOf(lots)) {
            if (!lot.state().isSpendable() || !lot.hasExpiredBy(now) || lot.held().isPositive()) {
                continue;
            }
            Money lapsed = lot.amount();
            lot.expire();
            // The key's day is the BUSINESS-zone day, not the instant's UTC prefix: a sweep firing at
            // 01:15 Cairo used to key on the previous UTC day, quietly coupling idempotency to the host zone.
            record(CreditMovement.of(id, lot.id(), MovementKind.EXPIRE, lapsed, null, null,
                    "EXPIRE:" + lot.id() + ":"
                            + java.time.LocalDate.ofInstant(now, com.example.demo.shared.domain.time.BusinessTime.ZONE),
                    now, by, "goodwill lapsed"));
        }
    }

    /**
     * Pay a lot back to the customer in money.
     *
     * <p>The lot refuses if it is goodwill — a gift is spendable with us and nothing else — or if any of it is
     * promised to a checkout in flight. Both refusals live on the lot, where the source is, rather than in
     * whichever screen happened to ask.
     *
     * <p><strong>This records the decision; it does not move the money.</strong> A lot has no payment session
     * of its own — it may be the residue of three cancellations across two orders — so there is nothing here
     * to refund against. The payout is arranged through the payment module and its reference is written into
     * the movement, which is why the caller must supply one: the record follows the money, never precedes it.
     *
     * @return what was paid out
     */
    public Money refundOut(UUID lotId, String idempotencyKey, Instant at, UUID by, String reason) {
        requireUsable();
        if (pendingWithKey(idempotencyKey).isPresent()) {
            return Money.zero(lotById(lotId).orElseThrow().currency());
        }
        CreditLot lot = lotById(lotId)
                .orElseThrow(() -> new IllegalArgumentException("no lot " + lotId + " on this account"));
        Money paid = lot.amount();
        lot.refundOut();
        record(CreditMovement.of(id, lot.id(), MovementKind.REFUND_OUT, paid, null, lot.bookingReference(),
                idempotencyKey, at, by, reason));
        return paid;
    }

    // ── reads ────────────────────────────────────────────────────────────────────────────────

    /**
     * {@inheritDoc}
     *
     * <p>Deliberately not the old behaviour. What this replaced summed grants, subtracted every usage, and then
     * dropped any currency that came out non-positive — so a customer overdrawn by forty and a customer with
     * exactly nothing read identically, and nothing could tell you which lot was wrong. Here the balance is a
     * sum of lot amounts that cannot be negative, so there is no negative to hide.
     */
    @Override
    public UsableCredit usableCreditAt(Instant now) {
        if (status != CustomerCreditAccountStatus.USABLE) {
            return UsableCredit.noCredit();
        }
        return UsableCredit.of(lots.stream().filter(lot -> lot.isSpendableAt(now)).toList());
    }

    public UUID id() {
        return id;
    }

    public UUID customerId() {
        return customerId;
    }

    public CustomerCreditAccountStatus status() {
        return status;
    }

    /** Every lot, oldest first — the read surface for a statement. */
    public List<CreditLot> lots() {
        return List.copyOf(lots);
    }

    /** When the current freeze began — {@code null} while usable, or on a freeze older than the column. */
    public Instant blockedAt() {
        return blockedAt;
    }

    /**
     * Freeze the account: spending, holding and cashing out refuse until somebody unfreezes it. Money still
     * comes <em>in</em> — see {@link #grant}.
     *
     * <p>The moment is kept so {@link #unblock} can measure how long the customer was locked out.
     *
     * @return whether anything changed — an already-frozen account keeps its original {@code blockedAt},
     *         because the freeze the caller wants already holds and re-stamping it would shorten what the
     *         customer is owed back
     */
    public boolean block(Instant at) {
        if (status == CustomerCreditAccountStatus.BLOCKED) {
            return false;
        }
        this.status = CustomerCreditAccountStatus.BLOCKED;
        this.blockedAt = Objects.requireNonNull(at, "a freeze begins at a moment");
        return true;
    }

    /**
     * Lift the freeze — and give back the time it stole.
     *
     * <p>While the account was frozen the customer could not spend, but goodwill expiry dates kept running;
     * a long enough freeze would quietly confiscate a gift the customer never had a chance to use. So every
     * lot that is open, expiring, and was not already lapsed <em>when the freeze began</em> has its date
     * pushed out by the frozen span. A lot that had already lapsed before the freeze is not resurrected, and
     * refundable lots have no date to move.
     *
     * <p>Accounts frozen before {@code blockedAt} existed unblock without a shift — the span is unknowable,
     * and inventing one would restate credit on a guess.
     *
     * @return what the freeze came to, or empty when the account was not frozen (asking twice is a caller
     *         whose question has been answered — nothing moves twice)
     */
    public Optional<Unfrozen> unblock(Instant at) {
        if (status != CustomerCreditAccountStatus.BLOCKED) {
            return Optional.empty();
        }
        this.status = CustomerCreditAccountStatus.USABLE;
        Instant began = this.blockedAt;
        this.blockedAt = null;
        if (began == null) {
            return Optional.of(new Unfrozen(null, null, 0));
        }
        java.time.Duration frozen = java.time.Duration.between(began, at);
        int deferred = 0;
        if (!frozen.isNegative() && !frozen.isZero()) {
            for (CreditLot lot : lots) {
                if (lot.state().isSpendable() && lot.source().expires() && !lot.hasExpiredBy(began)) {
                    lot.deferExpiry(frozen);
                    deferred++;
                }
            }
        }
        return Optional.of(new Unfrozen(began, frozen, deferred));
    }

    /** What lifting a freeze came to — for the ledger entry that records it. */
    public record Unfrozen(Instant blockedSince, java.time.Duration frozen, int goodwillLotsDeferred) {
    }

    /**
     * Hand the queued movements to the repository. Called once, on save, and clears the queue.
     *
     * <p>Package-private to {@code domain} and its infrastructure: nothing else may drain this, or movements
     * are lost while the lots that assume them are written.
     */
    public List<CreditMovement> drainPendingMovements() {
        List<CreditMovement> drained = List.copyOf(pending);
        pending.clear();
        return drained;
    }

    // ── internals ────────────────────────────────────────────────────────────────────────────

    private void record(CreditMovement movement) {
        pending.add(movement);
    }

    private Optional<CreditMovement> pendingWithKey(String key) {
        return pending.stream().filter(m -> m.idempotencyKey().equals(key)).findFirst();
    }

    private Optional<CreditLot> lotById(UUID lotId) {
        return lots.stream().filter(lot -> lot.id().equals(lotId)).findFirst();
    }

    private List<CreditLot> spendableAt(Instant now, Currency checkoutCurrency) {
        return lots.stream()
                .filter(lot -> lot.isSpendableAt(now))
                .sorted(AllocationPolicy.forCheckout(checkoutCurrency))
                .toList();
    }

    private void requireUsable() {
        if (status != CustomerCreditAccountStatus.USABLE) {
            throw new CreditException.AccountBlocked(customerId);
        }
    }

    /** What a hold came to, and what could not be reached. */
    public record Hold(Money total, List<Line> lines, List<Currency> skippedForMissingRate) {

        /** One lot's share of a hold — in the lot's currency, in the checkout's, and the rate between. */
        public record Line(UUID lotId, Money inLotCurrency, Money inCheckoutCurrency, BigDecimal fxRate) {
        }
    }

    /** Deterministic ordering for statements — oldest lot first. */
    public static Comparator<CreditLot> byAge() {
        return Comparator.comparing(CreditLot::grantedAt).thenComparing(CreditLot::id);
    }
}
