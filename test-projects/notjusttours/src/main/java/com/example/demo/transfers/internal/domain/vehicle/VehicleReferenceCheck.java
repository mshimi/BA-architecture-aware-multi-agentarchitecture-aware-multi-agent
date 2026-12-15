package com.example.demo.transfers.internal.domain.vehicle;

import java.util.UUID;

/**
 * Domain gate for a {@code transferref} vehicle reference: whether the given vehicle id refers to a valid, active
 * reference vehicle. Supplied by the application layer (backed by the {@code transferref} read API) so the
 * {@link SupplierVehicle} can enforce "a supplier vehicle may only reference / be activated against an active
 * reference vehicle" without the domain knowing about other modules.
 */
@FunctionalInterface
public interface VehicleReferenceCheck {

    boolean isActive(UUID vehicleId);
}
