package com.example.demo.transfers.internal.application.listeners;

import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierEvent;
import com.example.demo.transfers.internal.application.usecases.trip.DeactivateTripUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.DeactivateVehicleUseCase;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Reconciles a supplier's transfer when the supplier goes offline. A supplier that is deactivated (or suspended)
 * can no longer run trips, so all its active trips are deactivated. When the supplier stops offering the
 * {@code TRANSFERS} service, its whole transfer is stood down — all active vehicles (which cascades their trips)
 * and any remaining active trips. Reuses the existing deactivate use cases; runs after the supplier change commits.
 */
@Component
class TransfersSupplierDeactivationListener {

    private final TripDeactivationLookup trips;
    private final SupplierVehicleDeactivationLookup vehicles;
    private final DeactivateTripUseCase deactivateTrip;
    private final DeactivateVehicleUseCase deactivateVehicle;

    TransfersSupplierDeactivationListener(TripDeactivationLookup trips, SupplierVehicleDeactivationLookup vehicles,
            DeactivateTripUseCase deactivateTrip, DeactivateVehicleUseCase deactivateVehicle) {
        this.trips = trips;
        this.vehicles = vehicles;
        this.deactivateTrip = deactivateTrip;
        this.deactivateVehicle = deactivateVehicle;
    }

    @ApplicationModuleListener
    void on(SupplierEvent.Deactivated event) {
        deactivateAllTrips(event.supplierId());
    }

    @ApplicationModuleListener
    void on(SupplierEvent.Suspended event) {
        deactivateAllTrips(event.supplierId());
    }

    @ApplicationModuleListener
    void on(SupplierEvent.ServiceRemoved event) {
        if (event.service() != ServiceType.TRANSFERS) {
            return;
        }
        deactivateAllVehicles(event.supplierId()); // cascades each vehicle's trips
        deactivateAllTrips(event.supplierId());     // stand down any remaining active trips
    }

    private void deactivateAllTrips(UUID supplierId) {
        for (UUID tripId : trips.activeTripIdsBySupplier(supplierId)) {
            deactivateTrip.execute(new DeactivateTripUseCase.Command(supplierId, tripId));
        }
    }

    private void deactivateAllVehicles(UUID supplierId) {
        for (UUID vehicleId : vehicles.activeVehicleIdsBySupplier(supplierId)) {
            deactivateVehicle.execute(new DeactivateVehicleUseCase.Command(supplierId, vehicleId));
        }
    }
}
