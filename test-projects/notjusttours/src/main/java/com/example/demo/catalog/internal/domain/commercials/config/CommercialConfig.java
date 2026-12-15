package com.example.demo.catalog.internal.domain.commercials.config;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * The per-excursion commercial policy: how competing prices/offers resolve. One row per excursion (keyed by
 * excursion id); when an excursion has none, {@link #defaults} applies (cheapest-first, best offer).
 *
 * <p>The platform markup is <strong>no longer</strong> part of this config — it moved to the {@code markup}
 * module, which resolves a scoped percentage at quote time. This row carries the conflict/offer resolution
 * strategies plus the showcase "from" price settings: the {@link #referencePax() reference pax} it is quoted for
 * and the {@link #rateWindowDays() rolling window} it is scanned over.
 *
 * <p>Persisted as its own entity so the commercials side stays fully decoupled from the {@code Excursion}
 * aggregate (it only ever reads the excursion). Unknown/invalid strategy values fall back to the defaults, so
 * old or partial rows stay usable.
 */
@Entity
@Table(name = "excursion_commercial_configs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CommercialConfig extends AbstractAggregateRoot<CommercialConfig> {

    /** The party size the showcase "from" price is quoted for when none is set (a typical small group). */
    public static final int DEFAULT_REFERENCE_PAX = 2;

    /** The rolling window (days from today) the showcase "from" price is scanned over when none is set. */
    public static final int DEFAULT_RATE_WINDOW_DAYS = 30;

    /** The owning excursion id — this is the primary key (one config per excursion). */
    @Id
    @Column(name = "excursion_id")
    private UUID excursionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "conflict_strategy", nullable = false)
    private ConflictStrategy conflict;

    @Enumerated(EnumType.STRING)
    @Column(name = "offer_strategy", nullable = false)
    private OfferStrategy offer;

    /**
     * The party size the showcase "from" price is computed for — the group size that selects the bracket for a
     * group-priced (Private) excursion; ignored for per-person (Shared) pricing, which always quotes one seat.
     * Nullable so old rows (written before this column) still load; {@link #referencePax()} defaults a null.
     */
    @Column(name = "reference_pax")
    private Integer referencePax;

    /**
     * The rolling window, in days from today, the showcase "from" price is scanned over. Nullable so old rows
     * (written before this column) still load; {@link #rateWindowDays()} defaults a null.
     */
    @Column(name = "rate_window_days")
    private Integer rateWindowDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private CommercialConfigStatus status;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private CommercialConfig(UUID excursionId, ConflictStrategy conflict, OfferStrategy offer, int referencePax,
            int rateWindowDays) {
        this.excursionId = excursionId;
        this.conflict = conflict;
        this.offer = offer;
        this.referencePax = referencePax;
        this.rateWindowDays = rateWindowDays;
        this.status = CommercialConfigStatus.ACTIVE;
        this.updatedAt = Instant.now();
    }

    /** The policy used when an excursion has not set one: cheapest price wins, best offer applied. */
    public static CommercialConfig defaults(UUID excursionId) {
        return new CommercialConfig(excursionId, ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST,
                DEFAULT_REFERENCE_PAX, DEFAULT_RATE_WINDOW_DAYS);
    }

    /** Build/replace a config, falling back to the defaults for a null field so a config is always usable. */
    public static CommercialConfig of(UUID excursionId, ConflictStrategy conflict, OfferStrategy offer,
            Integer referencePax, Integer rateWindowDays) {
        return new CommercialConfig(
                excursionId,
                conflict == null ? ConflictStrategy.CHEAPEST_FIRST : conflict,
                offer == null ? OfferStrategy.APPLY_BEST : offer,
                coercePax(referencePax),
                coerceWindow(rateWindowDays));
    }

    /** Overwrite this config's policy in place (keeps the same excursion id / row) and re-activate it. */
    public void update(ConflictStrategy conflict, OfferStrategy offer, Integer referencePax, Integer rateWindowDays) {
        this.conflict = conflict == null ? ConflictStrategy.CHEAPEST_FIRST : conflict;
        this.offer = offer == null ? OfferStrategy.APPLY_BEST : offer;
        this.referencePax = coercePax(referencePax);
        this.rateWindowDays = coerceWindow(rateWindowDays);
        this.status = CommercialConfigStatus.ACTIVE;
        this.updatedAt = Instant.now();
    }

    /** A reference pax must be a positive party size; a null or non-positive value falls back to the default. */
    private static int coercePax(Integer referencePax) {
        return referencePax != null && referencePax >= 1 ? referencePax : DEFAULT_REFERENCE_PAX;
    }

    /** A rate window must be a positive number of days; a null or non-positive value falls back to the default. */
    private static int coerceWindow(Integer rateWindowDays) {
        return rateWindowDays != null && rateWindowDays >= 1 ? rateWindowDays : DEFAULT_RATE_WINDOW_DAYS;
    }

    /** Retire this config (no-op if already inactive); the excursion then falls back to the defaults. */
    public boolean deactivate() {
        if (!status.isActive()) {
            return false;
        }
        this.status = CommercialConfigStatus.INACTIVE;
        this.updatedAt = Instant.now();
        return true;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public ConflictStrategy conflict() {
        return conflict;
    }

    public OfferStrategy offer() {
        return offer;
    }

    /**
     * The party size the showcase "from" price is quoted for — the group size that selects the bracket for a
     * group-priced excursion. Always {@code >= 1}; a null (old row) or non-positive stored value reads back as
     * {@link #DEFAULT_REFERENCE_PAX}.
     */
    public int referencePax() {
        return referencePax != null && referencePax >= 1 ? referencePax : DEFAULT_REFERENCE_PAX;
    }

    /**
     * The rolling window (days from today) the showcase "from" price is scanned over. Always {@code >= 1}; a null
     * (old row) or non-positive stored value reads back as {@link #DEFAULT_RATE_WINDOW_DAYS}.
     */
    public int rateWindowDays() {
        return rateWindowDays != null && rateWindowDays >= 1 ? rateWindowDays : DEFAULT_RATE_WINDOW_DAYS;
    }

    /** The config's lifecycle status (see {@link CommercialConfigStatus}). */
    public CommercialConfigStatus status() {
        return status;
    }

    public boolean isActive() {
        return status.isActive();
    }
}
