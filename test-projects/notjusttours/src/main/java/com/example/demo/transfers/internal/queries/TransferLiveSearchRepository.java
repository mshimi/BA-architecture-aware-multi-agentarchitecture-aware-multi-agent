package com.example.demo.transfers.internal.queries;

import com.example.demo.transfers.internal.domain.live.TransferLive;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Storefront read over the {@code transfer_lives} projection: the {@code LIVE} transfer options serving a route
 * that can carry at least {@code pax} passengers, projected straight into {@link TransferOptionView} and ordered
 * cheapest-first by the base-currency sort key. The date/booking-window filter is applied by the handler (it is
 * per-row). Package-private — used by the queries + pricing handlers.
 */
interface TransferLiveSearchRepository extends Repository<TransferLive, UUID> {

    @Query("select new com.example.demo.transfers.internal.queries.TransferOptionView("
            + "tl.tripId, tl.supplierId, tl.supplierName, tl.vehicleMake, tl.vehicleModel, tl.vehicleCategory, tl.maxPax, "
            + "tl.vehicleImageId, tl.features.airConditioning, tl.features.wifi, tl.features.childSeat, "
            + "tl.features.wheelchairAccessible, tl.startAreaName, tl.targetAreaName, tl.price.amount, "
            + "tl.price.currency, tl.cancellationPolicy, tl.horizonDays, tl.releaseHours, tl.zoneId) "
            + "from TransferLive tl "
            + "where tl.startArea = :startArea and tl.targetArea = :targetArea "
            + "and tl.maxPax >= :pax and tl.state = :state "
            + "order by tl.priceBase.amount asc")
    List<TransferOptionView> search(@Param("startArea") UUID startArea, @Param("targetArea") UUID targetArea,
            @Param("pax") int pax, @Param("state") TransferLiveState state);

    /** The single projected option for a trip in the given state (at most one {@code LIVE} row per trip). */
    @Query("select new com.example.demo.transfers.internal.queries.TransferOptionView("
            + "tl.tripId, tl.supplierId, tl.supplierName, tl.vehicleMake, tl.vehicleModel, tl.vehicleCategory, tl.maxPax, "
            + "tl.vehicleImageId, tl.features.airConditioning, tl.features.wifi, tl.features.childSeat, "
            + "tl.features.wheelchairAccessible, tl.startAreaName, tl.targetAreaName, tl.price.amount, "
            + "tl.price.currency, tl.cancellationPolicy, tl.horizonDays, tl.releaseHours, tl.zoneId) "
            + "from TransferLive tl "
            + "where tl.tripId = :tripId and tl.state = :state")
    Optional<TransferOptionView> findByTripId(@Param("tripId") UUID tripId, @Param("state") TransferLiveState state);
}
