package com.example.demo.transfers;

import java.util.UUID;

/**
 * Domain events emitted by the {@code transfers} module's {@code SupplierTransfer} aggregate — one per operation.
 * Every event carries the {@code supplierTransferId} (the aggregate) and, where relevant, the affected child id
 * (a supplier-vehicle id, or a trip's vehicle / trip id). Sealed so consumers can exhaustively {@code switch};
 * published automatically when the aggregate is saved (it {@code registerEvent}s these).
 */
public sealed interface TransfersEvent {

    /** The supplier transfer the event is about. */
    UUID supplierTransferId();

    // ── SupplierTransfer ──────────────────────────────────────────────────────────
    record SupplierTransferCreated(UUID supplierTransferId, UUID supplierId) implements TransfersEvent {
    }

    // ── Vehicles ──────────────────────────────────────────────────────────────────
    record VehicleRegistered(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    record VehicleMaxPaxChanged(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    record VehicleFeaturesUpdated(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    record VehicleImageAssigned(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    record VehicleImageRemoved(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    record VehicleActivated(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    record VehicleDeactivated(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    record VehicleRetired(UUID supplierTransferId, UUID supplierVehicleId) implements TransfersEvent {
    }

    // ── Trips ─────────────────────────────────────────────────────────────────────
    record TripRegistered(UUID supplierTransferId, UUID vehicleId) implements TransfersEvent {
    }

    record TripRemoved(UUID supplierTransferId, UUID tripId) implements TransfersEvent {
    }

    record TripActivated(UUID supplierTransferId, UUID tripId) implements TransfersEvent {
    }

    record TripDeactivated(UUID supplierTransferId, UUID tripId) implements TransfersEvent {
    }

    // ── Configuration ─────────────────────────────────────────────────────────────
    record ConfigurationUpdated(UUID supplierTransferId) implements TransfersEvent {
    }

    record ConfigurationReset(UUID supplierTransferId) implements TransfersEvent {
    }

    record ConfigurationActivated(UUID supplierTransferId) implements TransfersEvent {
    }

    record ConfigurationDeactivated(UUID supplierTransferId) implements TransfersEvent {
    }
}
