package com.example.demo.transfers.internal.domain.live;

import com.example.demo.shared.domain.money.Money;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import java.util.UUID;

/**
 * The denormalized snapshot a {@link TransferLive} row carries — everything the storefront needs to show a
 * bookable trip without joining other modules. It bundles the trip's owning supplier, its vehicle (with the
 * {@code transferref} make/model/category resolved), its route (with the {@code geography} area names resolved),
 * its price and its booking rules (cancellation policy + booking window). The recompute service assembles this
 * from the authoritative {@code SupplierTransfer} state plus cross-module reads, then hands it to
 * {@link TransferLive#create} / {@link TransferLive#refresh}.
 *
 * <p>Resolved labels ({@code supplierName}, {@code vehicleMake/Model}, {@code start/targetAreaName}) may be
 * {@code null} if their source reference no longer resolves; the ids are always present.
 */
public record TransferLiveSnapshot(
        UUID supplierId,
        String supplierName,
        UUID supplierVehicleId,
        UUID referenceVehicleId,
        String vehicleMake,
        String vehicleModel,
        VehicleCategory vehicleCategory,
        int maxPax,
        UUID vehicleImageId,
        VehicleFeatures features,
        UUID startArea,
        String startAreaName,
        UUID targetArea,
        String targetAreaName,
        Money price,
        Money priceBase,
        CancellationPolicy cancellationPolicy,
        int horizonDays,
        int releaseHours,
        /**
         * The IANA zone the START area's city runs on — what the booking window and release cutoff are measured
         * in. Frozen into the projection at recompute so the quote path does not look it up per request.
         */
        String zoneId) {
}
