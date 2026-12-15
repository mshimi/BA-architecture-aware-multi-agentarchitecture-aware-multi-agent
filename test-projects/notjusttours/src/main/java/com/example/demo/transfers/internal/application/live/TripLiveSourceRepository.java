package com.example.demo.transfers.internal.application.live;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.internal.domain.suppliertransfer.Trip;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Source reads the recompute uses over {@link Trip}: one trip's own data (for building its snapshot), and the
 * fan-out lookups that turn a supplier / vehicle / area change into the affected trip ids. Package-private — used
 * only by the live recompute in this package.
 */
interface TripLiveSourceRepository extends Repository<Trip, UUID> {

    @Query("select new com.example.demo.transfers.internal.application.live.TripLiveSourceRepository$TripSource("
            + "t.supplierId, t.vehicleId, t.startArea, t.targetArea, t.price.amount, t.price.currency, t.state.status) "
            + "from Trip t where t.id = :tripId")
    Optional<TripSource> findTripSource(@Param("tripId") UUID tripId);

    @Query("select t.id from Trip t where t.supplierId = :supplierId and t.state.status = :status")
    List<UUID> tripIdsBySupplier(@Param("supplierId") UUID supplierId, @Param("status") TripState.Status status);

    @Query("select t.id from Trip t where t.vehicleId = :supplierVehicleId and t.state.status = :status")
    List<UUID> tripIdsByVehicle(@Param("supplierVehicleId") UUID supplierVehicleId, @Param("status") TripState.Status status);

    @Query("select t.id from Trip t where t.vehicleId in :supplierVehicleIds and t.state.status = :status")
    List<UUID> tripIdsByVehicles(@Param("supplierVehicleIds") Collection<UUID> supplierVehicleIds,
            @Param("status") TripState.Status status);

    @Query("select t.id from Trip t where (t.startArea = :areaId or t.targetArea = :areaId) and t.state.status = :status")
    List<UUID> tripIdsByArea(@Param("areaId") UUID areaId, @Param("status") TripState.Status status);

    @Query("select t.id from Trip t where t.state.status = :status")
    List<UUID> allTripIds(@Param("status") TripState.Status status);

    default List<UUID> activeTripIdsBySupplier(UUID supplierId) {
        return tripIdsBySupplier(supplierId, TripState.Status.ACTIVE);
    }

    default List<UUID> activeTripIdsByVehicle(UUID supplierVehicleId) {
        return tripIdsByVehicle(supplierVehicleId, TripState.Status.ACTIVE);
    }

    default List<UUID> activeTripIdsByVehicles(Collection<UUID> supplierVehicleIds) {
        return supplierVehicleIds.isEmpty() ? List.of() : tripIdsByVehicles(supplierVehicleIds, TripState.Status.ACTIVE);
    }

    default List<UUID> activeTripIdsByArea(UUID areaId) {
        return tripIdsByArea(areaId, TripState.Status.ACTIVE);
    }

    default List<UUID> allActiveTripIds() {
        return allTripIds(TripState.Status.ACTIVE);
    }

    /** A trip's snapshot source: owner, its supplier vehicle, route, price and lifecycle status. */
    record TripSource(UUID supplierId, UUID supplierVehicleId, UUID startArea, UUID targetArea,
                      BigDecimal priceAmount, Currency priceCurrency, TripState.Status status) {
    }
}
