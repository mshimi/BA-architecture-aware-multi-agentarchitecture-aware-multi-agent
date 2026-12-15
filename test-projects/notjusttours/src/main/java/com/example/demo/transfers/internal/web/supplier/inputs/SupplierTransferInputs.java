package com.example.demo.transfers.internal.web.supplier.inputs;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationTier;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Request bodies for the transfers <strong>supplier</strong> write controllers, plus their request → domain
 * conversions. Owned by the supplier web slice so its API surface can evolve independently of the admin slice
 * (which keeps its own copy under {@code admin.inputs}). {@code public} so the sibling supplier controllers can
 * reference these types across the sub-package boundary.
 */
public final class SupplierTransferInputs {

    private SupplierTransferInputs() {
    }

    /** Register a vehicle: the {@code transferref} vehicle it is based on, its capacity and features. */
    public record RegisterVehicleRequest(@NotNull UUID vehicleId, @Min(1) int maxPax,
                                         @Valid FeaturesRequest features) {
    }

    /** The features / amenities of a vehicle (all default to {@code false}). */
    public record FeaturesRequest(boolean airConditioning, boolean wifi, boolean childSeat,
                                  boolean wheelchairAccessible) {
    }

    /** Change a vehicle's maximum passenger count. */
    public record MaxPaxRequest(@Min(1) int maxPax) {
    }

    /**
     * Register a trip: its route (start → target area), the vehicle it runs on and its price amount. When
     * {@code roundTrip} is set, both directions are registered at the same price (the return leg swaps the areas);
     * it defaults to {@code false} (a single one-way trip) when omitted.
     */
    public record RegisterTripRequest(@NotNull UUID vehicleId, @NotNull UUID startArea, @NotNull UUID targetArea,
                                      @NotNull @Positive BigDecimal amount, boolean roundTrip) {
    }

    /** The transfer's booking rules — used both to create a transfer and to update its config. */
    public record TransferConfigRequest(@Valid @NotNull CancellationPolicyRequest cancellationPolicy,
                                        @Min(0) int horizonDays, @Min(0) int releaseHours, @NotNull Currency currency) {
    }

    /** A tiered cancellation policy: a name, optional notes and its refund tiers. */
    public record CancellationPolicyRequest(String name, String notes,
                                            @NotEmpty List<@Valid CancellationTierRequest> tiers) {
    }

    /** One refund tier: {@code refundPercent}% back when cancelled at least {@code hoursBeforeDeparture} hours out. */
    public record CancellationTierRequest(@Min(0) int hoursBeforeDeparture, @Min(0) @Max(100) int refundPercent) {
    }

    /** Convert the web feature flags to the domain value object (a missing body → all-false). */
    public static VehicleFeatures features(FeaturesRequest request) {
        return request == null
                ? VehicleFeatures.of(false, false, false, false)
                : VehicleFeatures.of(request.airConditioning(), request.wifi(), request.childSeat(),
                        request.wheelchairAccessible());
    }

    /** Build the domain cancellation policy from the request (tiers are ordered + validated by the VO). */
    public static CancellationPolicy cancellationPolicy(CancellationPolicyRequest request) {
        List<CancellationTier> tiers = request.tiers() == null ? List.of()
                : request.tiers().stream()
                        .map(tier -> new CancellationTier(tier.hoursBeforeDeparture(), tier.refundPercent(), 0))
                        .toList();
        return CancellationPolicy.create(request.name(), request.notes(), tiers);
    }
}
