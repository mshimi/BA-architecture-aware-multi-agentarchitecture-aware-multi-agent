package com.example.demo.transfers.internal.application.listeners;

import com.example.demo.geography.GeographyEvent;
import com.example.demo.transfers.internal.application.usecases.trip.DeactivateTripUseCase;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway.AreaInfo;
import java.util.Optional;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Reconciles trips when a {@code geography} area is deactivated: every active trip whose start or target is that
 * area (across all suppliers) is deactivated, since it can no longer run. Geography emits a single
 * {@link GeographyEvent.AreaStateChanged} for any area change, so the listener re-reads the area's current state
 * and acts only when it is now inactive. Reuses the existing {@link DeactivateTripUseCase}.
 */
@Component
class TransfersAreaDeactivationListener {

    private final GeographyGateway geography;
    private final TripDeactivationLookup trips;
    private final DeactivateTripUseCase deactivateTrip;

    TransfersAreaDeactivationListener(GeographyGateway geography, TripDeactivationLookup trips,
            DeactivateTripUseCase deactivateTrip) {
        this.geography = geography;
        this.trips = trips;
        this.deactivateTrip = deactivateTrip;
    }

    @ApplicationModuleListener
    void on(GeographyEvent.AreaStateChanged event) {
        Optional<Boolean> active = geography.area(event.areaId()).map(AreaInfo::active);
        if (active.isEmpty() || active.get()) {
            return; // still active (or no longer resolvable) — nothing to reconcile
        }
        for (TripDeactivationLookup.TripTarget target : trips.activeTripsByArea(event.areaId())) {
            deactivateTrip.execute(new DeactivateTripUseCase.Command(target.supplierId(), target.tripId()));
        }
    }
}
