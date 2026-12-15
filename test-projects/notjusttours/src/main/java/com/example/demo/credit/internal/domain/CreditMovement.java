package com.example.demo.credit.internal.domain;

import com.example.demo.shared.domain.Ids;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One entry in the ledger — a thing that happened to a lot.
 *
 * <p><strong>Append-only.</strong> No setters, static factories only, and a database trigger that raises on
 * {@code UPDATE} or {@code DELETE}. That is not belt-and-braces: Modulith redelivers events, so "this handler
 * ran twice" is a normal Tuesday, and the difference between a duplicate insert (caught by the idempotency
 * key) and a silent mutation of history is the difference between an inconvenience and an unprovable ledger.
 *
 * <p>A mistake is corrected by a compensating entry — a {@link MovementKind#REVERSAL} — never by editing the
 * entry that was wrong. Which means the ledger can always answer "what did we think at the time?" as well as
 * "what is true now".
 *
 * <h2>Why this exists alongside the lots</h2>
 *
 * The lots carry the position and splitting shows the chain, but neither can express a <em>hold</em>: a claim
 * on money that may never be honoured, which must not split anything and must leave nothing behind if the
 * checkout is abandoned. Nor can a chain be made idempotent — {@link #idempotencyKey} is what stops a
 * redelivered event granting the same refund twice.
 *
 * <h2>What each entry can answer</h2>
 *
 * It carries {@code orderId} <em>and</em> {@code bookingReference}. The model this replaces had one on the
 * hold and the other on the spend, so a hold and the spend it became were not joinable — you could not ask
 * "which credit paid for BKG-123" or "what did order X actually consume". One row type, both keys, both
 * questions answerable with an index scan.
 */
@Entity
@Table(name = "customer_credit_movements", indexes = {
        @Index(name = "idx_credit_movements_account", columnList = "account_id, occurred_at"),
        @Index(name = "idx_credit_movements_lot", columnList = "lot_id"),
        @Index(name = "idx_credit_movements_claim", columnList = "claim_id"),
        @Index(name = "idx_credit_movements_booking", columnList = "booking_reference")})
public class CreditMovement {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    /** The lot this happened to. Every movement names exactly one. */
    @Column(name = "lot_id", nullable = false)
    private UUID lotId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 32)
    private MovementKind kind;

    /**
     * How much moved, <strong>in the lot's own currency</strong>. Always positive — the kind says which way.
     *
     * <p>Signed amounts were considered and rejected: a negative that means "out" in one row and "correction"
     * in another is how ledgers become unreadable. The kind is the direction.
     */
    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "amount", nullable = false,
            precision = 19, scale = 4))
    @AttributeOverride(name = "currency", column = @Column(name = "currency", nullable = false, length = 3))
    private Money amount;

    /**
     * The same money in the currency the customer was actually transacting in — {@code null} when no
     * conversion was involved.
     *
     * <p>Recorded, never subtracted. A lot's balance only ever moves by amounts in the lot's own currency;
     * this is here so a statement can show the customer what they saw at the time, and so an FX dispute can be
     * settled from the record rather than by recomputing at today's rate.
     */
    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "converted_amount", precision = 19, scale = 4))
    @AttributeOverride(name = "currency", column = @Column(name = "converted_currency", length = 3))
    private Money convertedAmount;

    /** The rate used, if any — recorded at the moment, never looked up again. */
    @Column(name = "fx_rate", precision = 19, scale = 6)
    private BigDecimal fxRate;

    /**
     * The claim this was for — an ORDER's id on checkout traffic, a PAYOUT REQUEST's id on payout traffic
     * (the idempotency key's prefix says which); {@code null} on a grant, an expiry or an operator cash-out.
     * Renamed from {@code order_id} (V17) when payout requests started taking holds: a request is not an
     * order, and reusing the old name would have made the log lie about what the hold was for.
     */
    @Column(name = "claim_id")
    private UUID claimId;

    /** The booking this was for — {@code null} where none applies. */
    @Column(name = "booking_reference", length = 64)
    private String bookingReference;

    /**
     * What makes this movement happen at most once.
     *
     * <p>Unique-indexed. Modulith redelivers, an operator double-clicks, a reconciliation job reruns — all
     * normal, and all of them must produce one row. Keys are deterministic and named after the act:
     * {@code GRANT:<owedId>}, {@code HOLD:<orderId>}, {@code SPEND:<orderId>}, {@code RELEASE:<orderId>},
     * {@code REVERSE:<owedId>}, {@code EXPIRE:<lotId>:<date>}.
     */
    @Column(name = "idempotency_key", nullable = false, length = 200)
    private String idempotencyKey;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** Who did it — {@code null} only where the system did. */
    @Column(name = "acted_by")
    private UUID actedBy;

    /** Why. Never optional: a figure that moved without a stated reason cannot be reconstructed later. */
    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    protected CreditMovement() {
    }

    private CreditMovement(UUID accountId, UUID lotId, MovementKind kind, Money amount, Money convertedAmount,
            BigDecimal fxRate, UUID claimId, String bookingReference, String idempotencyKey,
            Instant occurredAt, UUID actedBy, String reason) {
        this.id = Ids.newId();
        this.accountId = Objects.requireNonNull(accountId, "a movement belongs to an account");
        this.lotId = Objects.requireNonNull(lotId, "a movement names its lot");
        this.kind = Objects.requireNonNull(kind, "a movement has a kind");
        this.amount = requirePositive(amount);
        this.convertedAmount = convertedAmount;
        this.fxRate = fxRate;
        this.claimId = claimId;
        this.bookingReference = bookingReference;
        this.idempotencyKey = requireText(idempotencyKey, "a movement needs an idempotency key");
        this.occurredAt = Objects.requireNonNull(occurredAt, "a movement happens at a moment");
        this.actedBy = actedBy;
        this.reason = requireText(reason, "a movement needs a reason");
    }

    static CreditMovement of(UUID accountId, UUID lotId, MovementKind kind, Money amount, UUID claimId,
            String bookingReference, String idempotencyKey, Instant at, UUID by, String reason) {
        return new CreditMovement(accountId, lotId, kind, amount, null, null, claimId, bookingReference,
                idempotencyKey, at, by, reason);
    }

    /** A movement that crossed currencies — the rate and the converted figure ride along, unsubtracted. */
    static CreditMovement converted(UUID accountId, UUID lotId, MovementKind kind, Money amount,
            Money convertedAmount, BigDecimal fxRate, UUID claimId, String bookingReference,
            String idempotencyKey, Instant at, UUID by, String reason) {
        return new CreditMovement(accountId, lotId, kind, amount, convertedAmount, fxRate, claimId,
                bookingReference, idempotencyKey, at, by, reason);
    }

    // ── reads ────────────────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID accountId() {
        return accountId;
    }

    public UUID lotId() {
        return lotId;
    }

    public MovementKind kind() {
        return kind;
    }

    public Money amount() {
        return amount;
    }

    public Money convertedAmount() {
        return convertedAmount;
    }

    public BigDecimal fxRate() {
        return fxRate;
    }

    public UUID claimId() {
        return claimId;
    }

    public String bookingReference() {
        return bookingReference;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public UUID actedBy() {
        return actedBy;
    }

    public String reason() {
        return reason;
    }

    private static Money requirePositive(Money amount) {
        Objects.requireNonNull(amount, "a movement needs an amount");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("a movement moves something: " + amount);
        }
        return amount;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
