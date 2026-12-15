package com.example.demo.transfers.internal.domain.suppliertransfer;

import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicle;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import com.example.demo.transfers.internal.domain.vehicle.VehicleReferenceCheck;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Embeddable;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLRestriction;

/**
 * The supplier vehicles of a {@link SupplierTransfer} — an embeddable value object wrapping the collection so the
 * aggregate never exposes a raw mutable list. The vehicles are owned by the aggregate (cascade). It is the single
 * entry point for the collection: adding a vehicle and editing an individual one (by its id) are delegated here,
 * each locating the target {@link SupplierVehicle} and calling its own method. Vehicles are never removed — they
 * are {@link #retire(UUID) retired} via a state change.
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierVehicles {

    // Only non-retired vehicles are ever loaded into the aggregate; retired rows are kept in the DB but filtered out.
    @OneToMany(cascade = CascadeType.ALL)
    @JoinColumn(name = "supplier_transfer_id")
    @SQLRestriction("status <> 'RETIRED'")
    private List<SupplierVehicle> vehicles = new ArrayList<>();

    /** Add a supplier vehicle to the collection. */
    public void addVehicle(SupplierVehicle vehicle) {
        vehicles.add(Objects.requireNonNull(vehicle, "vehicle"));
    }

    /** Whether the collection holds a valid (active / bookable) vehicle with the given id. */
    public boolean hasValidVehicle(UUID id) {
        return vehicles.stream().anyMatch(vehicle -> vehicle.hasId(id) && vehicle.isActive());
    }

    /** The number of active (bookable) vehicles. */
    public int activeCount() {
        return (int) vehicles.stream().filter(SupplierVehicle::isActive).count();
    }

    /** Change the maximum passenger count of one vehicle. */
    public void changeMaxPax(UUID id, int maxPax) {
        require(id).changeMaxPax(maxPax);
    }

    /** Replace the features / amenities of one vehicle. */
    public void updateFeatures(UUID id, VehicleFeatures features) {
        require(id).updateFeatures(features);
    }

    /** Attach (or replace) one vehicle's photo; returns the displaced image id for media cleanup. */
    public UUID assignImage(UUID id, UUID imageId) {
        return require(id).assignImage(imageId);
    }

    /** Drop one vehicle's photo; returns the removed image id for media cleanup. */
    public UUID removeImage(UUID id) {
        return require(id).removeImage();
    }

    /** Activate one vehicle — validating its reference vehicle is (still) active via {@code referenceCheck}. */
    public void activate(UUID id, VehicleReferenceCheck referenceCheck) {
        require(id).activate(referenceCheck);
    }

    /** Deactivate one vehicle. */
    public void deactivate(UUID id) {
        require(id).deactivate();
    }

    /** Retire one vehicle. */
    public void retire(UUID id) {
        require(id).retire();
    }

    /** Locate the vehicle with the given id, or fail if the collection has none. */
    private SupplierVehicle require(UUID id) {
        return vehicles.stream()
                .filter(vehicle -> vehicle.hasId(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no supplier vehicle with id: " + id));
    }
}
