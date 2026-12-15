package com.example.demo.transfers.internal.domain.live;

import com.example.demo.shared.domain.money.Money;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The storefront-facing <strong>projection</strong> of one sellable transfer — a single {@code transfers}
 * {@code Trip} (a route + vehicle + price a supplier offers) that is currently bookable. The transfers-module
 * counterpart of the catalog module's {@code LiveExcursion}.
 *
 * <p>This is a <em>read model, not an invariant aggregate</em>: its existence in state {@link TransferLiveState#LIVE
 * LIVE} is the public-visibility predicate, and it is rebuilt from authoritative {@code SupplierTransfer} state by
 * an event-driven recompute — never edited directly by callers. Because the trip's vehicle, route areas and
 * supplier live in <em>other</em> modules (no single parent transfers table to join), the row
 * <strong>denormalizes</strong> the resolved labels (make/model, area names, supplier name) alongside the ids, so
 * the storefront can read it with no cross-module joins.
 *
 * <p>Identity: a <strong>surrogate</strong> {@code id}; the projected trip is {@code tripId}. History is
 * append-only — a row moves {@code LIVE → REMOVED} only ({@link #takeOffSale()}); a trip that goes live again mints
 * a fresh row, so at most one {@code LIVE} row exists per {@code tripId} (enforced by the application; a partial
 * unique index {@code (trip_id) WHERE state = 'LIVE'} is the intended DB guard).
 */
@Entity
@Table(name = "transfer_lives")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferLive {

    @Id
    private UUID id;

    /** The projected {@code Trip} (the visibility key — looked up by {@code (tripId, state = LIVE)}). */
    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    // ── Supplier (owner) ────────────────────────────────────────────────────────────
    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /** Resolved supplier company name (denormalized from the {@code supplier} module); null if unresolved. */
    @Column(name = "supplier_name")
    private String supplierName;

    // ── Vehicle (the trip's supplier vehicle + its transferref reference, resolved) ───
    @Column(name = "supplier_vehicle_id", nullable = false)
    private UUID supplierVehicleId;

    @Column(name = "reference_vehicle_id", nullable = false)
    private UUID referenceVehicleId;

    /** Resolved from {@code transferref} (denormalized); null if the reference vehicle no longer resolves. */
    @Column(name = "vehicle_make")
    private String vehicleMake;

    @Column(name = "vehicle_model")
    private String vehicleModel;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category")
    private VehicleCategory vehicleCategory;

    @Column(name = "max_pax", nullable = false)
    private int maxPax;

    @Column(name = "vehicle_image_id")
    private UUID vehicleImageId;

    /** The vehicle's features/amenities (reused {@link VehicleFeatures} embeddable). */
    @Embedded
    private VehicleFeatures features;

    // ── Route (geography areas + resolved names) ──────────────────────────────────────
    @Column(name = "start_area", nullable = false)
    private UUID startArea;

    /** Resolved start-area name (denormalized from {@code geography}); null if unresolved. */
    @Column(name = "start_area_name")
    private String startAreaName;

    @Column(name = "target_area", nullable = false)
    private UUID targetArea;

    @Column(name = "target_area_name")
    private String targetAreaName;

    // ── Price + booking rules (from the trip / its config) ────────────────────────────
    /** The trip's price (immutable in the domain), in its own currency — the display price. Reused {@link Money}. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "price_amount")),
        @AttributeOverride(name = "currency", column = @Column(name = "price_currency", length = 3))
    })
    private Money price;

    /**
     * The price converted to the platform <strong>base currency</strong> — the cross-currency <strong>sort key</strong>
     * (the transfers counterpart of {@code LiveExcursion.fromPriceBaseAmount}). Stored as {@link Money} so both the
     * base amount and the base currency are captured; storefront price sorting orders by {@code price_base_amount}.
     */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "price_base_amount")),
        @AttributeOverride(name = "currency", column = @Column(name = "price_base_currency", length = 3))
    })
    private Money priceBase;

    /** The transfer's cancellation policy at the time — a tiered value object, snapshotted as a JSON document. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cancellation_policy")
    private CancellationPolicy cancellationPolicy;

    /** Booking horizon — how many days ahead bookings open (from the config). */
    @Column(name = "horizon_days", nullable = false)
    private int horizonDays;

    /** Release window — how many hours before departure bookings close (from the config). */
    @Column(name = "release_hours", nullable = false)
    private int releaseHours;

    /**
     * The IANA zone the start area's city runs on — what the booking window and the release cutoff are measured
     * in. Denormalised here at recompute so the quote path reads one row rather than walking area → city.
     *
     * <p>Nullable, with a DDL default: the {@code not null}-free add is what keeps {@code ddl-auto=update} from
     * failing silently on the populated table, and every existing row was Egypt anyway.
     */
    @Column(name = "zone_id", length = 64)
    @org.hibernate.annotations.ColumnDefault("'Africa/Cairo'")
    private String zoneId;

    // ── Lifecycle ─────────────────────────────────────────────────────────────────────
    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false)
    private TransferLiveState state;

    @Column(name = "live_at", nullable = false)
    private Instant liveAt;

    /** Stamped when the row is taken off sale; null while {@code LIVE}. */
    @Column(name = "removed_at")
    private Instant removedAt;

    /**
     * Mint a fresh {@code LIVE} row for {@code tripId} from the resolved {@code snapshot} (called by the recompute
     * when a trip becomes sellable and no live row exists yet).
     */
    public static TransferLive create(UUID tripId, TransferLiveSnapshot snapshot) {
        TransferLive live = new TransferLive();
        live.id = UUID.randomUUID();
        live.tripId = Objects.requireNonNull(tripId, "tripId");
        live.apply(snapshot);
        live.state = TransferLiveState.LIVE;
        live.liveAt = Instant.now();
        return live;
    }

    /**
     * Refresh the denormalized snapshot of a still-live row (e.g. the vehicle's capacity/features changed, an area
     * or vehicle was renamed, or the config's cancellation policy / booking window changed). The identity, route
     * and price are immutable and simply re-applied unchanged.
     */
    public void refresh(TransferLiveSnapshot snapshot) {
        apply(snapshot);
    }

    /** Take the row off sale — {@code LIVE → REMOVED}, stamping {@code removedAt}. Idempotent (no-op if removed). */
    public void takeOffSale() {
        if (state == TransferLiveState.REMOVED) {
            return;
        }
        state = TransferLiveState.REMOVED;
        removedAt = Instant.now();
    }

    /** Copy the snapshot onto the row (shared by create + refresh). */
    private void apply(TransferLiveSnapshot s) {
        this.supplierId = s.supplierId();
        this.supplierName = s.supplierName();
        this.supplierVehicleId = s.supplierVehicleId();
        this.referenceVehicleId = s.referenceVehicleId();
        this.vehicleMake = s.vehicleMake();
        this.vehicleModel = s.vehicleModel();
        this.vehicleCategory = s.vehicleCategory();
        this.maxPax = s.maxPax();
        this.vehicleImageId = s.vehicleImageId();
        this.features = s.features();
        this.startArea = s.startArea();
        this.startAreaName = s.startAreaName();
        this.targetArea = s.targetArea();
        this.targetAreaName = s.targetAreaName();
        this.price = s.price();
        this.priceBase = s.priceBase();
        this.cancellationPolicy = s.cancellationPolicy();
        this.horizonDays = s.horizonDays();
        this.releaseHours = s.releaseHours();
        this.zoneId = s.zoneId();
    }
}
