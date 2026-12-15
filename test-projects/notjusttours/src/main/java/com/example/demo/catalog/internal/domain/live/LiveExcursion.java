package com.example.demo.catalog.internal.domain.live;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The catalog's live-excursions projection: one denormalized row per publicly sellable excursion, rebuilt from
 * catalog state by the recompute service and persisted here. This is a <strong>read model</strong>, not an
 * aggregate with invariants — row existence is the public-visibility predicate (published AND priced AND
 * bookable inside the excursion's own rate window), so the type carries the projected shape and identity only.
 *
 * <p><strong>Invariant:</strong> at most one <em>LIVE</em> row per excursion. A row moves one way only — LIVE →
 * REMOVED (never back) — so going live again after removal mints a fresh row; an excursion therefore accumulates
 * many REMOVED rows (its history) beside at most one LIVE. The one-LIVE rule is enforced by the application; a
 * partial unique index on {@code (excursion_id) WHERE state = 'LIVE'} is the intended database guard.
 *
 * <p>The projected shape: identity and {@link State}, the slug, the excursion type and transfer requirement, the
 * {@code from} price (with its offer amount and kind, plus the pre-offer base for strike-through), the
 * {@link SocialProof} block, the sellable-date list the calendar filters on, and the live / removed timestamps.
 * {@code LiveExcursionFactory} builds it and {@code RecalculateUseCase} refreshes it; nothing else writes here.
 */
@Entity
@Table(name = "live_excursions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LiveExcursion {


    /** Surrogate primary key of the projection row. */
    @Id
    private UUID id;

    /** The id of the excursion this row projects. */
    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    /** The excursion's storefront slug — the public URL key for its catalog card. */
    @Column(name = "slug", nullable = false)
    private String slug;

    /** The excursion's pricing/structure type. */
    @Enumerated(EnumType.STRING)
    @Column(name = "excursion_type", nullable = false)
    private ExcursionType excursionType;

    /** Whether hotel transfer is required, optional, or unavailable for this excursion. */
    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_requirement", nullable = false)
    private TransferRequirement transferRequirement;

    /** ON-REQUEST feature: instant payment or supplier-confirmed pay-later — the card badge fact. */
    @Enumerated(EnumType.STRING)
    @Column(name = "confirmation_mode", nullable = false)
    private ConfirmationMode confirmationMode;

    /** The projection's lifecycle state. */
    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false)
    private State state;

    /** The storefront "from …" price (list + optional offer); null while no rate is resolvable. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "currency", column = @Column(name = "from_price_currency", length = 3)),
        @AttributeOverride(name = "amount", column = @Column(name = "from_price_amount")),
        @AttributeOverride(name = "offerAmount", column = @Column(name = "from_price_offer_amount")),
        @AttributeOverride(name = "offerKind", column = @Column(name = "from_price_offer_kind"))
    })
    private FromPrice fromPrice;

    /**
     * The effective {@link #fromPrice} (after-offer, else list) converted to a single base currency (EUR), for a
     * correct cross-currency {@code PRICE} sort — the native {@code from_price_amount} values are each in their own
     * excursion's cost currency and can't be compared directly. Display still uses the native {@link #fromPrice};
     * this is a sort key only. Null when there is no price.
     */
    @Column(name = "from_price_base_amount")
    private BigDecimal fromPriceBaseAmount;

    /** Booking / review trust signals — both the displayed (fake) and the actual (real) figures. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "fakeBookingCount", column = @Column(name = "fake_booking_count")),
        @AttributeOverride(name = "realBookingCount", column = @Column(name = "real_booking_count")),
        @AttributeOverride(name = "fakeReviewCount", column = @Column(name = "fake_review_count")),
        @AttributeOverride(name = "realReviewCount", column = @Column(name = "real_review_count")),
        @AttributeOverride(name = "fakeAverageRating", column = @Column(name = "fake_average_rating")),
        @AttributeOverride(name = "realAverageRating", column = @Column(name = "real_average_rating"))
    })
    private SocialProof socialProof;

    /**
     * The dates (over a bounded rolling horizon) this excursion is <em>sellable</em> on — has a scheduled, priced,
     * bookable departure — precomputed by the recompute from the excursion's commercials. Stored as a jsonb array of
     * ISO date strings ({@code "yyyy-MM-dd"}) so the exact serialized form is fixed and the storefront date filter's
     * {@code jsonb_exists(sellable_dates, :isoDate)} membership test matches reliably. Empty when nothing is sellable.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sellable_dates")
    private List<String> sellableDates;

    /** When this row first became {@link State#LIVE} — always set. */
    @Column(name = "live_at", nullable = false)
    private Instant liveAt;

    /** When this row was last moved to {@link State#REMOVED}; null while it is live. */
    @Column(name = "removed_at")
    private Instant removedAt;

    /**
     * Create a live projection row for a publicly sellable excursion — a fresh surrogate id, state
     * {@link State#LIVE} and {@code liveAt} stamped now (never removed). The projected card fields are supplied by
     * the recompute from the excursion's current catalog state; {@code fromPrice} may be {@code null} when no rate
     * is resolvable.
     */
    public static LiveExcursion create(UUID excursionId, String slug, ExcursionType excursionType,
            TransferRequirement transferRequirement, ConfirmationMode confirmationMode, FromPrice fromPrice,
            BigDecimal fromPriceBaseAmount, List<String> sellableDates, SocialProof socialProof) {
        LiveExcursion live = new LiveExcursion();
        live.id = UUID.randomUUID();
        live.excursionId = Objects.requireNonNull(excursionId, "excursionId must not be null");
        live.slug = Objects.requireNonNull(slug, "slug must not be null");
        live.excursionType = Objects.requireNonNull(excursionType, "excursionType must not be null");
        live.transferRequirement = Objects.requireNonNull(transferRequirement, "transferRequirement must not be null");
        live.confirmationMode = Objects.requireNonNull(confirmationMode, "confirmationMode must not be null");
        live.fromPrice = fromPrice; // nullable — no rate resolvable yet
        live.fromPriceBaseAmount = fromPriceBaseAmount; // nullable — the base-currency sort key for the from-price
        live.sellableDates = sellableDates == null ? List.of() : List.copyOf(sellableDates);
        live.socialProof = Objects.requireNonNull(socialProof, "socialProof must not be null");
        live.state = State.LIVE;
        live.liveAt = Instant.now();
        return live;
    }

    /**
     * Refresh this live row's storefront "from …" price and sellable dates — e.g. after a price / schedule / offer
     * change moved the cheapest rate or the availability window rolled forward. Only touches those projected fields;
     * the row stays {@link State#LIVE}.
     */
    public void refresh(FromPrice fromPrice, BigDecimal fromPriceBaseAmount, List<String> sellableDates) {
        this.fromPrice = fromPrice;
        this.fromPriceBaseAmount = fromPriceBaseAmount;
        this.sellableDates = sellableDates == null ? List.of() : List.copyOf(sellableDates);
    }

    /**
     * Refresh the projected card facts (type, transfer requirement) from current catalog state — the fields a
     * recompute previously never touched, which left the row describing yesterday's excursion after a type or
     * transfer change (A4). The slug is fixed at creation and identity fields never move.
     */
    public void refreshCard(ExcursionType excursionType, TransferRequirement transferRequirement,
            ConfirmationMode confirmationMode) {
        this.excursionType = Objects.requireNonNull(excursionType, "excursionType must not be null");
        this.transferRequirement = Objects.requireNonNull(transferRequirement, "transferRequirement must not be null");
        this.confirmationMode = Objects.requireNonNull(confirmationMode, "confirmationMode must not be null");
    }

    /**
     * Refresh the social-proof figures from their current sources — the recompute keeps the card's trust
     * numbers as current as its price; before this, a row minted before its first review would show zero
     * forever, because only a fresh mint ever read the provider.
     */
    public void refreshSocialProof(SocialProof socialProof) {
        this.socialProof = Objects.requireNonNull(socialProof, "socialProof must not be null");
    }

    /**
     * Take this row off sale — flip it to {@link State#REMOVED} and stamp {@code removedAt} with the moment it
     * happened, so it drops out of the storefront while the row (and its editorial / historical fields) is kept.
     * Idempotent: a no-op when the row is already removed, so at-least-once event delivery is safe.
     */
    public void takeOffSale() {
        if (state == State.REMOVED) {
            return;
        }
        state = State.REMOVED;
        removedAt = Instant.now();
    }
}
