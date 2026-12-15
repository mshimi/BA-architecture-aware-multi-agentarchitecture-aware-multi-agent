package com.example.demo.transfers.internal.application.listeners;

import com.example.demo.transferref.TransferRefEvent;
import com.example.demo.transfers.internal.application.usecases.vehicle.DeactivateVehicleUseCase;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Reconciles supplier vehicles when a {@code transferref} reference vehicle is deactivated: every active supplier
 * vehicle based on it (across all suppliers) is deactivated — which in turn cascades to that vehicle's trips (see
 * {@code SupplierTransfer.deactivateVehicle}). Transferref emits a single {@link TransferRefEvent.VehicleStateChanged}
 * for any vehicle change, so the listener re-reads the vehicle's current state and acts only when it is now
 * inactive. Reuses the existing {@link DeactivateVehicleUseCase}.
 */
@Component
class TransfersVehicleDeactivationListener {

    private final TransferRefGateway transferRef;
    private final SupplierVehicleDeactivationLookup vehicles;
    private final DeactivateVehicleUseCase deactivateVehicle;

    TransfersVehicleDeactivationListener(TransferRefGateway transferRef, SupplierVehicleDeactivationLookup vehicles,
            DeactivateVehicleUseCase deactivateVehicle) {
        this.transferRef = transferRef;
        this.vehicles = vehicles;
        this.deactivateVehicle = deactivateVehicle;
    }

    @ApplicationModuleListener
    void on(TransferRefEvent.VehicleStateChanged event) {
        if (transferRef.activeVehicle(event.vehicleId()).isPresent()) {
            return; // still active (an activation, or no change) — nothing to reconcile
        }
        for (SupplierVehicleDeactivationLookup.VehicleTarget target
                : vehicles.activeVehiclesByReferenceVehicle(event.vehicleId())) {
            deactivateVehicle.execute(new DeactivateVehicleUseCase.Command(target.supplierId(), target.supplierVehicleId()));
        }
    }
}
