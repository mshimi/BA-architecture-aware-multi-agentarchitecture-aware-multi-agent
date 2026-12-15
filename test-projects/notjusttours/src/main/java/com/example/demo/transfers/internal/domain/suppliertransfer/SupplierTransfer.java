package com.example.demo.transfers.internal.domain.suppliertransfer;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transfers.TransfersEvent;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicle;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import com.example.demo.transfers.internal.domain.vehicle.VehicleReferenceCheck;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a supplier transfer — a transfer service offered by a supplier. It owns its
 * {@link SupplierTransferConfig configuration}, its {@link Trip trips} and its {@link SupplierVehicle vehicles}
 * (each collection wrapped in a value object rather than exposed as a raw list). The aggregate is the only entry
 * point: callers go through its methods, grouped below by area (vehicles / trips / configuration), which delegate
 * to the owned value objects / entities and register a {@link TransfersEvent} for each operation. No getters.
 *
 * <p>It also keeps a few <strong>derived, read-only</strong> metrics ({@code activeVehicleCount},
 * {@code activeTripCount}, {@code coveredAreaCount}) — never set by callers, recomputed by the aggregate itself
 * ({@link #recalculate()}) after every change.
 */
@Entity
@Table(name = "supplier_transfers")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierTransfer extends AbstractAggregateRoot<SupplierTransfer> {

    @Id
    private UUID id;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /** This supplier transfer's configuration — a child entity of the aggregate. */
    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "config_id")
    private SupplierTransferConfig config;

    /** This supplier transfer's trips — wrapped in a value object rather than exposed as a raw list. */
    @Embedded
    private Trips trips = new Trips();

    /** This supplier transfer's vehicles — wrapped in a value object rather than exposed as a raw list. */
    @Embedded
    private SupplierVehicles vehicles = new SupplierVehicles();

    // ── Derived metrics (read-only; recomputed by recalculate(), never set by callers) ──

    @Column(name = "active_vehicle_count", nullable = false)
    private int activeVehicleCount;

    @Column(name = "active_trip_count", nullable = false)
    private int activeTripCount;

    @Column(name = "covered_area_count", nullable = false)
    private int coveredAreaCount;

    // ── Create ────────────────────────────────────────────────────────────────────

    /**
     * Create a supplier transfer for {@code supplierId} (its identity is generated here), seeded with a
     * {@link SupplierTransferConfig configuration} built from the given booking rules and empty trips / vehicles.
     */
    public static SupplierTransfer create(UUID supplierId, CancellationPolicy cancellationPolicy, int horizonDays,
                                          int releaseHours, Currency currency) {
        UUID id = Objects.requireNonNull(supplierId, "supplierId");
        return create(id, SupplierTransferConfig.create(id, cancellationPolicy, horizonDays, releaseHours, currency));
    }

    /** Create a supplier transfer seeded with the default booking rules. */
    public static SupplierTransfer create(UUID supplierId) {
        UUID id = Objects.requireNonNull(supplierId, "supplierId");
        return create(id, SupplierTransferConfig.defaults(id));
    }

    private static SupplierTransfer create(UUID supplierId, SupplierTransferConfig config) {
        SupplierTransfer transfer = new SupplierTransfer();
        transfer.id = UUID.randomUUID();
        transfer.supplierId = supplierId;
        transfer.config = config;
        transfer.recalculate();
        transfer.registerEvent(new TransfersEvent.SupplierTransferCreated(transfer.id, supplierId));
        return transfer;
    }

    // ── Vehicles ──────────────────────────────────────────────────────────────────
    // Register a supplier vehicle and edit an existing one (by its id). Delegated to the SupplierVehicles VO,
    // which locates the target and calls the SupplierVehicle's own method. Vehicles are retired, never removed.

    /**
     * Register a vehicle on this supplier transfer (based on the {@code transferref} {@code vehicleId}, which must
     * be a valid active reference vehicle — checked via {@code referenceCheck}).
     */
    public void registerVehicle(UUID vehicleId, int maxPax, VehicleFeatures features,
                                VehicleReferenceCheck referenceCheck) {
        UUID supplierVehicleId = UUID.randomUUID();
        vehicles.addVehicle(SupplierVehicle.register(
                supplierVehicleId, supplierId, vehicleId, maxPax, features, referenceCheck));
        recalculate();
        registerEvent(new TransfersEvent.VehicleRegistered(id, supplierVehicleId));
    }

    /** Change the maximum passenger count of one of this transfer's vehicles. */
    public void changeVehicleMaxPax(UUID supplierVehicleId, int maxPax) {
        vehicles.changeMaxPax(supplierVehicleId, maxPax);
        recalculate();
        registerEvent(new TransfersEvent.VehicleMaxPaxChanged(id, supplierVehicleId));
    }

    /** Replace the features / amenities of one of this transfer's vehicles. */
    public void updateVehicleFeatures(UUID supplierVehicleId, VehicleFeatures features) {
        vehicles.updateFeatures(supplierVehicleId, features);
        recalculate();
        registerEvent(new TransfersEvent.VehicleFeaturesUpdated(id, supplierVehicleId));
    }

    /** Attach (or replace) a vehicle's photo; returns the displaced image id for media cleanup. */
    public UUID assignVehicleImage(UUID supplierVehicleId, UUID imageId) {
        UUID displaced = vehicles.assignImage(supplierVehicleId, imageId);
        recalculate();
        registerEvent(new TransfersEvent.VehicleImageAssigned(id, supplierVehicleId));
        return displaced;
    }

    /** Drop a vehicle's photo; returns the removed image id for media cleanup. */
    public UUID removeVehicleImage(UUID supplierVehicleId) {
        UUID displaced = vehicles.removeImage(supplierVehicleId);
        recalculate();
        registerEvent(new TransfersEvent.VehicleImageRemoved(id, supplierVehicleId));
        return displaced;
    }

    /** Activate one of this transfer's vehicles — its reference vehicle must (still) be active ({@code referenceCheck}). */
    public void activateVehicle(UUID supplierVehicleId, VehicleReferenceCheck referenceCheck) {
        vehicles.activate(supplierVehicleId, referenceCheck);
        recalculate();
        registerEvent(new TransfersEvent.VehicleActivated(id, supplierVehicleId));
    }

    /**
     * Deactivate one of this transfer's vehicles. Cascades to its trips: every active trip running on this vehicle
     * is deactivated too (a deactivated vehicle can't run trips), each raising its own {@code TripDeactivated}.
     */
    public void deactivateVehicle(UUID supplierVehicleId) {
        vehicles.deactivate(supplierVehicleId);
        List<UUID> deactivatedTrips = trips.deactivateByVehicle(supplierVehicleId);
        recalculate();
        registerEvent(new TransfersEvent.VehicleDeactivated(id, supplierVehicleId));
        deactivatedTrips.forEach(tripId -> registerEvent(new TransfersEvent.TripDeactivated(id, tripId)));
    }

    /**
     * Retire one of this transfer's vehicles (the "removal" — a state change, not a delete). Cascades to its trips:
     * every trip running on this vehicle is removed too (a retired vehicle can no longer run any trip), each raising
     * its own {@code TripRemoved}.
     */
    public void retireVehicle(UUID supplierVehicleId) {
        vehicles.retire(supplierVehicleId);
        List<UUID> removedTrips = trips.removeByVehicle(supplierVehicleId);
        recalculate();
        registerEvent(new TransfersEvent.VehicleRetired(id, supplierVehicleId));
        removedTrips.forEach(tripId -> registerEvent(new TransfersEvent.TripRemoved(id, tripId)));
    }

    // ── Trips ─────────────────────────────────────────────────────────────────────
    // Register a trip and edit an existing one (by its id). Delegated to the Trips VO. A trip's vehicle must be a
    // valid (active) vehicle of THIS transfer — enforced here (a cross-VO invariant). Trips are removed via a
    // state change, never deleted.

    /**
     * Register a trip on this supplier transfer — from {@code startArea} to {@code targetArea} at {@code amount}
     * (priced in the configuration's currency), running on {@code vehicleId}, which must be a valid (active)
     * vehicle of this transfer.
     */
    public void registerTrip(UUID vehicleId, UUID startArea, UUID targetArea, BigDecimal amount) {
        if (!vehicles.hasValidVehicle(vehicleId)) {
            throw new IllegalArgumentException("trip vehicle is not a valid vehicle of this transfer: " + vehicleId);
        }
        Money price = config().price(amount);
        trips.addTrip(supplierId, vehicleId, startArea, targetArea, price);
        recalculate();
        registerEvent(new TransfersEvent.TripRegistered(id, vehicleId));
    }

    /**
     * Register a round trip — two trips on {@code vehicleId} at the same {@code amount}: the outbound
     * {@code areaA → areaB} and the return {@code areaB → areaA}. The two areas must differ (a round trip within a
     * single area is meaningless). Both legs are added in this one call, so they succeed or fail together.
     */
    public void registerRoundTrip(UUID vehicleId, UUID areaA, UUID areaB, BigDecimal amount) {
        if (Objects.equals(areaA, areaB)) {
            throw new IllegalArgumentException("a round trip requires two different areas");
        }
        registerTrip(vehicleId, areaA, areaB, amount);
        registerTrip(vehicleId, areaB, areaA, amount);
    }

    /** Remove one of this transfer's trips (the "removal" — a state change, not a delete). */
    public void removeTrip(UUID tripId) {
        trips.removeTrip(tripId);
        recalculate();
        registerEvent(new TransfersEvent.TripRemoved(id, tripId));
    }

    /** Activate one of this transfer's trips. */
    public void activateTrip(UUID tripId) {
        trips.activate(tripId);
        recalculate();
        registerEvent(new TransfersEvent.TripActivated(id, tripId));
    }

    /** Deactivate one of this transfer's trips. */
    public void deactivateTrip(UUID tripId) {
        trips.deactivate(tripId);
        recalculate();
        registerEvent(new TransfersEvent.TripDeactivated(id, tripId));
    }

    // ── Configuration ─────────────────────────────────────────────────────────────
    // Update / reset the configuration and toggle its state. Delegated to the config entity, which is never null
    // — a missing one falls back to (and is seeded with) the supplier defaults.

    /**
     * Update this transfer's booking rules (cancellation policy, horizon, release window, currency). Changing the
     * currency removes all trips (state → {@code REMOVED}), since their prices were quoted in the old currency.
     */
    public void updateConfiguration(CancellationPolicy cancellationPolicy, int horizonDays, int releaseHours,
                                    Currency currency) {
        boolean currencyChanged = config().update(cancellationPolicy, horizonDays, releaseHours, currency);
        if (currencyChanged) {
            removeAllTripsForCurrencyChange();
        }
        recalculate();
        registerEvent(new TransfersEvent.ConfigurationUpdated(id));
    }

    /**
     * Reset this transfer's configuration to the supplier defaults.
     *
     * <p>The defaults carry a fixed currency, so a reset <em>is</em> a currency change whenever the transfer was
     * configured in anything else — and it removes the trips for exactly the reason
     * {@link #updateConfiguration} does: their prices were quoted in the old currency (D2). Without this, a supplier
     * configured in USD who reset ended up with an EUR config while their existing, still-live trips stayed priced
     * in USD, and every new trip was priced in EUR — mixing currencies inside one transfer, which the update path
     * explicitly forbids.
     */
    public void resetConfiguration() {
        Currency previousCurrency = config().currency();
        this.config = SupplierTransferConfig.defaults(supplierId);
        if (previousCurrency != config().currency()) {
            removeAllTripsForCurrencyChange();
            recalculate();
        }
        registerEvent(new TransfersEvent.ConfigurationReset(id));
    }

    /**
     * Remove every trip because the transfer's currency changed, raising a {@link TransfersEvent.TripRemoved} per
     * trip.
     *
     * <p>The per-trip events are the point (D1). The live projection reacts to a configuration change by resweeping
     * the transfer's <em>active</em> trips — and these have just stopped being active, so they fall outside that
     * fan-out. Without an event each, their {@code transfer_lives} rows stayed LIVE and remained searchable,
     * quotable and add-to-cart-able at old-currency prices until the 01:30 sweep. {@code retireVehicle} already
     * emitted per-trip events for the same reason.
     */
    private void removeAllTripsForCurrencyChange() {
        for (UUID removedTripId : trips.removeAll()) {
            registerEvent(new TransfersEvent.TripRemoved(id, removedTripId));
        }
    }

    /** Activate this transfer's configuration. */
    public void activateConfiguration() {
        config().activate();
        registerEvent(new TransfersEvent.ConfigurationActivated(id));
    }

    /** Deactivate this transfer's configuration. */
    public void deactivateConfiguration() {
        config().deactivate();
        registerEvent(new TransfersEvent.ConfigurationDeactivated(id));
    }

    // ── Internals ─────────────────────────────────────────────────────────────────

    /** The configuration — never {@code null}: a missing one is seeded from the supplier defaults. */
    private SupplierTransferConfig config() {
        if (config == null) {
            config = SupplierTransferConfig.defaults(supplierId);
        }
        return config;
    }

    /** Recompute the derived metrics from the current collections — the only place they are written. */
    private void recalculate() {
        this.activeVehicleCount = vehicles.activeCount();
        this.activeTripCount = trips.activeCount();
        this.coveredAreaCount = trips.coveredAreaCount();
    }
}
