package com.example.demo.transfers.internal.queries;

import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
import java.util.UUID;

/**
 * Admin read model for one vehicle of a supplier transfer. The transfers-owned fields ({@code maxPax},
 * {@code imageId}, the feature flags, lifecycle {@code status}) come from the {@code SupplierVehicle}; the
 * {@code make} / {@code model} / {@code category} are resolved from the {@code transferref} vehicle it is based on
 * ({@code null} if that reference vehicle no longer exists).
 */
public record TransferVehicleView(
        UUID id,
        UUID vehicleId,
        String make,
        String model,
        VehicleCategory category,
        int maxPax,
        UUID imageId,
        boolean airConditioning,
        boolean wifi,
        boolean childSeat,
        boolean wheelchairAccessible,
        SupplierVehicleState.Status status) {
}
