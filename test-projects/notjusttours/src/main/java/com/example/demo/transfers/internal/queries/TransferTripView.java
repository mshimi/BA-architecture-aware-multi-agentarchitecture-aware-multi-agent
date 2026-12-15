package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Admin read model for one trip of a supplier transfer. Carries the raw ids plus the resolved labels: the
 * {@code vehicleLabel} (make + model, via the trip's supplier vehicle → {@code transferref}), the vehicle's
 * cover {@code vehicleImageId} (the supplier vehicle's own image, falling back to the reference vehicle's image)
 * and, for each endpoint, the area {@code name} plus its parent {@code city} (via {@code geography}) so the admin
 * can tell apart same-named areas in different cities. A label is {@code null} when its reference no longer exists.
 */
public record TransferTripView(
        UUID id,
        UUID vehicleId,
        String vehicleLabel,
        UUID vehicleImageId,
        UUID startArea,
        String startAreaName,
        String startAreaCity,
        UUID targetArea,
        String targetAreaName,
        String targetAreaCity,
        BigDecimal priceAmount,
        Currency priceCurrency,
        TripState.Status status) {
}
