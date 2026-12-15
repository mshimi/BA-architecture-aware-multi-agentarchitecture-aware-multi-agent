package com.example.demo.transfers.internal.domain.vehicle;

import com.example.demo.transfers.TransfersException;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A supplier vehicle — a plain entity (not an aggregate root) in the transfers module. It is a supplier's own
 * instance of a {@code transferref} vehicle (referenced by {@code vehicleId}): its maximum passenger count, an
 * optional photo ({@code imageId}), the {@link VehicleFeatures features} it offers and its
 * {@link SupplierVehicleState lifecycle state}. {@code id} / {@code supplierId} / {@code vehicleId} are set at
 * creation (identity + base vehicle); everything else is editable. No getters.
 */
@Entity
@Table(name = "supplier_vehicles")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierVehicle {

    @Id
    private UUID id;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /** The {@code transferref} vehicle this supplier vehicle is based on. */
    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    /** Maximum number of passengers this vehicle can carry. */
    @Column(name = "max_pax", nullable = false)
    private int maxPax;

    /** Media id of the supplier's own photo of the vehicle; {@code null} when none is set. */
    @Column(name = "image_id")
    private UUID imageId;

    /** The features / amenities the vehicle offers (air-conditioning, wifi, …). */
    @Embedded
    private VehicleFeatures features;

    /** The lifecycle state (status) of the supplier vehicle — starts {@code DRAFT}. */
    @Embedded
    private SupplierVehicleState state;

    /**
     * Register a supplier's vehicle (in the {@code DRAFT} state) with a caller-supplied identity. The reference
     * vehicle must be valid and active — checked via {@code referenceCheck}.
     */
    public static SupplierVehicle register(UUID id, UUID supplierId, UUID vehicleId, int maxPax,
                                           VehicleFeatures features, VehicleReferenceCheck referenceCheck) {
        Objects.requireNonNull(vehicleId, "vehicleId");
        if (!referenceCheck.isActive(vehicleId)) {
            throw new TransfersException.InvalidVehicle(vehicleId);
        }
        SupplierVehicle vehicle = new SupplierVehicle();
        vehicle.id = Objects.requireNonNull(id, "id");
        vehicle.supplierId = Objects.requireNonNull(supplierId, "supplierId");
        vehicle.vehicleId = vehicleId;
        vehicle.maxPax = requirePositive(maxPax);
        vehicle.features = Objects.requireNonNull(features, "features");
        vehicle.state = SupplierVehicleState.initial();
        return vehicle;
    }

    /** Change the maximum passenger count. */
    public void changeMaxPax(int maxPax) {
        this.maxPax = requirePositive(maxPax);
    }

    /** Replace the features / amenities. */
    public void updateFeatures(VehicleFeatures features) {
        this.features = Objects.requireNonNull(features, "features");
    }

    /**
     * Attach (or replace) the photo. Returns the <em>displaced</em> image id — the image that was set before, or
     * {@code null} — so the caller can ask the media module to delete the now-orphaned file.
     */
    public UUID assignImage(UUID imageId) {
        UUID displaced = this.imageId;
        this.imageId = Objects.requireNonNull(imageId, "imageId");
        return displaced;
    }

    /** Drop the photo. Returns the removed image id (or {@code null}) for media cleanup. */
    public UUID removeImage() {
        UUID displaced = this.imageId;
        this.imageId = null;
        return displaced;
    }

    /** Activate the vehicle — its reference vehicle must (still) be valid and active, checked via {@code referenceCheck}. */
    public void activate(VehicleReferenceCheck referenceCheck) {
        if (!referenceCheck.isActive(vehicleId)) {
            throw new TransfersException.InvalidVehicle(vehicleId);
        }
        this.state = SupplierVehicleState.of(SupplierVehicleState.Status.ACTIVE);
    }

    public void deactivate() {
        this.state = SupplierVehicleState.of(SupplierVehicleState.Status.INACTIVE);
    }

    public void retire() {
        this.state = SupplierVehicleState.of(SupplierVehicleState.Status.RETIRED);
    }

    /** Whether this is the supplier vehicle with the given id (an identity check, not a getter). */
    public boolean hasId(UUID id) {
        return this.id.equals(id);
    }

    /** Whether this vehicle is valid — i.e. in the active (bookable) state. */
    public boolean isActive() {
        return state != null && state.isActive();
    }

    private static int requirePositive(int maxPax) {
        if (maxPax < 1) {
            throw new IllegalArgumentException("maxPax must be at least 1");
        }
        return maxPax;
    }
}
