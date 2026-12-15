package com.example.demo.transfers.internal.application.live;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transfers.internal.application.live.ConfigLiveSourceRepository.ConfigSource;
import com.example.demo.transfers.internal.application.live.SupplierVehicleLiveSourceRepository.VehicleSource;
import com.example.demo.transfers.internal.application.live.TripLiveSourceRepository.TripSource;
import com.example.demo.transfers.internal.domain.live.TransferLiveSnapshot;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferConfigState;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import com.example.demo.transfers.internal.infrastructure.external.CurrencyGateway;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway.AreaInfo;
import com.example.demo.transfers.internal.infrastructure.external.SupplierGateway;
import com.example.demo.transfers.internal.infrastructure.external.SupplierGateway.SupplierInfo;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway.VehicleInfo;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds a {@link TransferLiveSnapshot} for a trip — the single place that decides whether a trip is
 * <strong>publicly sellable</strong> and, if so, assembles its denormalized storefront snapshot.
 *
 * <p>A trip is sellable when every part of the chain is in order: the trip, its supplier vehicle and the
 * transfer's config are all {@code ACTIVE}; its {@code transferref} reference vehicle is active (gives make /
 * model / category); and both {@code geography} areas exist and are active (give the area names). The price is
 * captured in its own currency and, for cross-currency sorting, converted to the platform
 * {@link #BASE_CURRENCY base currency}. Supplier / area / reference-vehicle <em>deactivations</em> also reach here
 * as a not-sellable result, but the existing reconciliation cascades already deactivate the trip, so most of the
 * time the {@code ACTIVE} check short-circuits.
 */
@Component
class TransferLiveFactory {

    /** The currency the sort key is normalized to (mirrors {@code LiveExcursion}'s EUR-normalized base amount). */
    private static final Currency BASE_CURRENCY = Currency.EUR;

    private final TripLiveSourceRepository trips;
    private final SupplierVehicleLiveSourceRepository vehicles;
    private final ConfigLiveSourceRepository configs;
    private final SupplierGateway suppliers;
    private final TransferRefGateway transferRef;
    private final GeographyGateway geography;
    private final CurrencyGateway currency;

    TransferLiveFactory(TripLiveSourceRepository trips, SupplierVehicleLiveSourceRepository vehicles,
            ConfigLiveSourceRepository configs, SupplierGateway suppliers, TransferRefGateway transferRef,
            GeographyGateway geography, CurrencyGateway currency) {
        this.trips = trips;
        this.vehicles = vehicles;
        this.configs = configs;
        this.suppliers = suppliers;
        this.transferRef = transferRef;
        this.geography = geography;
        this.currency = currency;
    }

    /** The trip's sellable snapshot, or empty when the trip is not (currently) publicly sellable. */
    Optional<TransferLiveSnapshot> buildSellableSnapshot(UUID tripId) {
        TripSource trip = trips.findTripSource(tripId).orElse(null);
        if (trip == null || trip.status() != TripState.Status.ACTIVE) {
            return Optional.empty();
        }
        VehicleSource vehicle = vehicles.findVehicleSource(trip.supplierVehicleId()).orElse(null);
        if (vehicle == null || vehicle.status() != SupplierVehicleState.Status.ACTIVE) {
            return Optional.empty();
        }
        ConfigSource config = configs.findConfigBySupplier(trip.supplierId()).orElse(null);
        if (config == null || config.status() != SupplierTransferConfigState.Status.ACTIVE) {
            return Optional.empty();
        }
        // Reference vehicle must be active (present in the "active" projection) — gives make / model / category.
        VehicleInfo reference = transferRef.activeVehicle(vehicle.referenceVehicleId()).orElse(null);
        if (reference == null) {
            return Optional.empty();
        }
        AreaInfo startArea = geography.area(trip.startArea()).orElse(null);
        AreaInfo targetArea = geography.area(trip.targetArea()).orElse(null);
        if (startArea == null || !startArea.active() || targetArea == null || !targetArea.active()) {
            return Optional.empty();
        }

        String supplierName = suppliers.supplier(trip.supplierId())
                .map(SupplierInfo::companyName).orElse(null);
        Money price = Money.of(trip.priceAmount(), trip.priceCurrency());
        BigDecimal baseAmount = currency.convert(trip.priceAmount(), trip.priceCurrency(), BASE_CURRENCY);
        Money priceBase = baseAmount == null ? null : Money.of(baseAmount, BASE_CURRENCY);
        VehicleFeatures features = VehicleFeatures.of(vehicle.airConditioning(), vehicle.wifi(),
                vehicle.childSeat(), vehicle.wheelchairAccessible());
        // Cover image: the supplier vehicle's own image if it has one, otherwise fall back to the
        // reference vehicle's image (the generic make/model photo from transferref).
        UUID coverImageId = vehicle.imageId() != null ? vehicle.imageId() : reference.imageId();

        return Optional.of(new TransferLiveSnapshot(
                trip.supplierId(), supplierName,
                trip.supplierVehicleId(), vehicle.referenceVehicleId(),
                reference.make(), reference.model(), reference.category(),
                vehicle.maxPax(), coverImageId, features,
                trip.startArea(), startArea.name(), trip.targetArea(), targetArea.name(),
                price, priceBase, config.cancellationPolicy(), config.horizonDays(), config.releaseHours(),
                startArea.zoneId()));
    }
}
