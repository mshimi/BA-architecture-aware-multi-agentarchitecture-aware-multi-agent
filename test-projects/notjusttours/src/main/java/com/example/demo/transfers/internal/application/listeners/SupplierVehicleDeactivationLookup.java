package com.example.demo.transfers.internal.application.listeners;

import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicle;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only lookups the event listeners use to find the supplier vehicles to deactivate — returning the
 * {@code (supplierId, supplierVehicleId)} pairs (or just ids) the {@code DeactivateVehicleUseCase} needs.
 * Package-private — used only by the listeners in this package.
 */
interface SupplierVehicleDeactivationLookup extends Repository<SupplierVehicle, UUID> {

    @Query("select sv.id from SupplierVehicle sv where sv.supplierId = :supplierId and sv.state.status = :status")
    List<UUID> vehicleIds(@Param("supplierId") UUID supplierId, @Param("status") SupplierVehicleState.Status status);

    @Query("select new com.example.demo.transfers.internal.application.listeners."
            + "SupplierVehicleDeactivationLookup$VehicleTarget(sv.supplierId, sv.id) from SupplierVehicle sv "
            + "where sv.vehicleId = :referenceVehicleId and sv.state.status = :status")
    List<VehicleTarget> vehiclesByReferenceVehicle(@Param("referenceVehicleId") UUID referenceVehicleId,
            @Param("status") SupplierVehicleState.Status status);

    /** Ids of the supplier's active vehicles. */
    default List<UUID> activeVehicleIdsBySupplier(UUID supplierId) {
        return vehicleIds(supplierId, SupplierVehicleState.Status.ACTIVE);
    }

    /** Active supplier vehicles (across all suppliers) based on the given {@code transferref} reference vehicle. */
    default List<VehicleTarget> activeVehiclesByReferenceVehicle(UUID referenceVehicleId) {
        return vehiclesByReferenceVehicle(referenceVehicleId, SupplierVehicleState.Status.ACTIVE);
    }

    /** A supplier vehicle and the supplier transfer that owns it. */
    record VehicleTarget(UUID supplierId, UUID supplierVehicleId) {
    }
}
