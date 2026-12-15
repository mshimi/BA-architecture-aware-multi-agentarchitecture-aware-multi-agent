package com.example.demo.transfers.internal.application.live;

import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicle;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Source reads the recompute uses over {@link SupplierVehicle}: one vehicle's snapshot data (capacity, image,
 * features, its {@code transferref} reference), and the reverse lookup from a {@code transferref} reference vehicle
 * to the supplier vehicles based on it. Package-private — used only by the live recompute in this package.
 */
interface SupplierVehicleLiveSourceRepository extends Repository<SupplierVehicle, UUID> {

    @Query("select new com.example.demo.transfers.internal.application.live."
            + "SupplierVehicleLiveSourceRepository$VehicleSource(sv.vehicleId, sv.maxPax, sv.imageId, "
            + "sv.features.airConditioning, sv.features.wifi, sv.features.childSeat, sv.features.wheelchairAccessible, "
            + "sv.state.status) from SupplierVehicle sv where sv.id = :supplierVehicleId")
    Optional<VehicleSource> findVehicleSource(@Param("supplierVehicleId") UUID supplierVehicleId);

    @Query("select sv.id from SupplierVehicle sv where sv.vehicleId = :referenceVehicleId")
    List<UUID> supplierVehicleIdsByReference(@Param("referenceVehicleId") UUID referenceVehicleId);

    /** A supplier vehicle's snapshot source: its reference vehicle, capacity, image, features and status. */
    record VehicleSource(UUID referenceVehicleId, int maxPax, UUID imageId, boolean airConditioning, boolean wifi,
                         boolean childSeat, boolean wheelchairAccessible, SupplierVehicleState.Status status) {
    }
}
