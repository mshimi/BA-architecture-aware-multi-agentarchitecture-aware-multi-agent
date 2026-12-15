package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * One bookable transfer option shown on the storefront — a projection of a {@code LIVE} {@link
 * com.example.demo.transfers.internal.domain.live.TransferLive TransferLive} row: the vehicle (make / model /
 * category / capacity / image / features), the resolved route area names, the price (in its own currency), the
 * cancellation policy and the booking window. {@code tripId} is what a booking references. Ordered cheapest-first
 * (by the base-currency sort key) by the query.
 */
public record TransferOptionView(
        UUID tripId,
        UUID supplierId,
        String supplierName,
        String vehicleMake,
        String vehicleModel,
        VehicleCategory vehicleCategory,
        int maxPax,
        UUID vehicleImageId,
        boolean airConditioning,
        boolean wifi,
        boolean childSeat,
        boolean wheelchairAccessible,
        String startAreaName,
        String targetAreaName,
        BigDecimal price,
        Currency currency,
        CancellationPolicy cancellationPolicy,
        int horizonDays,
        int releaseHours,
        /** The IANA zone the pickup time is wall time in — the start area's city's. */
        String zoneId) {

    /** That zone, or the business's own when the projection predates zones. */
    public java.time.ZoneId zone() {
        return zoneId == null
                ? com.example.demo.shared.domain.time.BusinessTime.ZONE
                : java.time.ZoneId.of(zoneId);
    }
}
