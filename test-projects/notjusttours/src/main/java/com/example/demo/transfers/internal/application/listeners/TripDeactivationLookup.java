package com.example.demo.transfers.internal.application.listeners;

import com.example.demo.transfers.internal.domain.suppliertransfer.Trip;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only lookups the event listeners use to find the trips to deactivate — returning the {@code (supplierId,
 * tripId)} pairs (or just ids) the {@code DeactivateTripUseCase} needs. Package-private — used only by the
 * listeners in this package.
 */
interface TripDeactivationLookup extends Repository<Trip, UUID> {

    @Query("select t.id from Trip t where t.supplierId = :supplierId and t.state.status = :status")
    List<UUID> tripIds(@Param("supplierId") UUID supplierId, @Param("status") TripState.Status status);

    @Query("select new com.example.demo.transfers.internal.application.listeners.TripDeactivationLookup$TripTarget("
            + "t.supplierId, t.id) from Trip t "
            + "where (t.startArea = :areaId or t.targetArea = :areaId) and t.state.status = :status")
    List<TripTarget> tripsByArea(@Param("areaId") UUID areaId, @Param("status") TripState.Status status);

    /** Ids of the supplier's active trips. */
    default List<UUID> activeTripIdsBySupplier(UUID supplierId) {
        return tripIds(supplierId, TripState.Status.ACTIVE);
    }

    /** Active trips (across all suppliers) whose start or target is the given area. */
    default List<TripTarget> activeTripsByArea(UUID areaId) {
        return tripsByArea(areaId, TripState.Status.ACTIVE);
    }

    /** A trip and the supplier transfer that owns it. */
    record TripTarget(UUID supplierId, UUID tripId) {
    }
}
