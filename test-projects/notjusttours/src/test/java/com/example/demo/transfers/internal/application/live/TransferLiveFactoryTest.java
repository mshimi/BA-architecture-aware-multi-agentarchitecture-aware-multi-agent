package com.example.demo.transfers.internal.application.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.application.live.ConfigLiveSourceRepository.ConfigSource;
import com.example.demo.transfers.internal.application.live.SupplierVehicleLiveSourceRepository.VehicleSource;
import com.example.demo.transfers.internal.application.live.TripLiveSourceRepository.TripSource;
import com.example.demo.transfers.internal.domain.live.TransferLiveSnapshot;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferConfigState;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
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
import org.junit.jupiter.api.Test;

/**
 * The sellability chain — the single decision "may the public buy this trip?". Every link is tested broken in
 * isolation because each guards a different failure mode: a stale trip, a parked vehicle, a suspended config, a
 * withdrawn reference model, a deactivated destination. A false positive here puts something unsellable on the
 * storefront; a false negative silently hides revenue.
 */
class TransferLiveFactoryTest {

    private final UUID tripId = UUID.randomUUID();
    private final UUID supplierId = UUID.randomUUID();
    private final UUID supplierVehicleId = UUID.randomUUID();
    private final UUID referenceVehicleId = UUID.randomUUID();
    private final UUID startArea = UUID.randomUUID();
    private final UUID targetArea = UUID.randomUUID();
    private final UUID vehicleImageId = UUID.randomUUID();
    private final UUID referenceImageId = UUID.randomUUID();
    private final CancellationPolicy policy = CancellationPolicy.defaults();

    private final InMemoryLiveSources.Trips trips = new InMemoryLiveSources.Trips();
    private final InMemoryLiveSources.Vehicles vehicles = new InMemoryLiveSources.Vehicles();
    private final InMemoryLiveSources.Configs configs = new InMemoryLiveSources.Configs();
    private final SupplierGateway suppliers = mock(SupplierGateway.class);
    private final TransferRefGateway transferRef = mock(TransferRefGateway.class);
    private final GeographyGateway geography = mock(GeographyGateway.class);
    private final CurrencyGateway currency = mock(CurrencyGateway.class);

    private final TransferLiveFactory factory = new TransferLiveFactory(
            trips, vehicles, configs, suppliers, transferRef, geography, currency);

    /** Wire the whole chain healthy; individual tests then break exactly one link. */
    private void healthyChain() {
        trips.with(tripId, new TripSource(supplierId, supplierVehicleId, startArea, targetArea,
                new BigDecimal("120.00"), Currency.USD, TripState.Status.ACTIVE));
        vehicles.with(supplierVehicleId, new VehicleSource(referenceVehicleId, 6, vehicleImageId,
                true, true, false, false, SupplierVehicleState.Status.ACTIVE));
        configs.with(supplierId, new ConfigSource(policy, 365, 48, Currency.USD,
                SupplierTransferConfigState.Status.ACTIVE));
        when(transferRef.activeVehicle(referenceVehicleId)).thenReturn(Optional.of(
                new VehicleInfo(referenceVehicleId, "Toyota", "HiAce", VehicleCategory.VAN, referenceImageId)));
        when(geography.area(startArea)).thenReturn(Optional.of(new AreaInfo(startArea, "Airport", "Cairo", "Africa/Cairo", true)));
        when(geography.area(targetArea)).thenReturn(Optional.of(new AreaInfo(targetArea, "Old Town", "Cairo", "Africa/Cairo", true)));
        when(suppliers.supplier(supplierId)).thenReturn(Optional.of(new SupplierInfo(supplierId, "Cairo Cars")));
        when(currency.convert(new BigDecimal("120.00"), Currency.USD, Currency.EUR))
                .thenReturn(new BigDecimal("110.40"));
    }

    // ── The happy path ──────────────────────────────────────────────────────────────

    @Test
    void aFullyHealthyChainYieldsTheCompleteStorefrontSnapshot() {
        healthyChain();

        TransferLiveSnapshot snapshot = factory.buildSellableSnapshot(tripId).orElseThrow();

        assertThat(snapshot.supplierName()).isEqualTo("Cairo Cars");
        assertThat(snapshot.vehicleMake()).isEqualTo("Toyota");
        assertThat(snapshot.vehicleModel()).isEqualTo("HiAce");
        assertThat(snapshot.vehicleCategory()).isEqualTo(VehicleCategory.VAN);
        assertThat(snapshot.maxPax()).isEqualTo(6);
        assertThat(snapshot.startAreaName()).isEqualTo("Airport");
        assertThat(snapshot.targetAreaName()).isEqualTo("Old Town");
        assertThat(snapshot.price()).isEqualTo(Money.of(new BigDecimal("120.00"), Currency.USD));
        // the sort key: same amount converted to the platform base currency (EUR)
        assertThat(snapshot.priceBase()).isEqualTo(Money.of(new BigDecimal("110.40"), Currency.EUR));
        assertThat(snapshot.cancellationPolicy()).isEqualTo(policy);
        assertThat(snapshot.horizonDays()).isEqualTo(365);
        assertThat(snapshot.releaseHours()).isEqualTo(48);
    }

    @Test
    void theSuppliersOwnVehiclePhotoWinsOverTheGenericReferencePhoto() {
        healthyChain();

        assertThat(factory.buildSellableSnapshot(tripId).orElseThrow().vehicleImageId())
                .isEqualTo(vehicleImageId);
    }

    @Test
    void withoutAnOwnPhotoTheReferenceVehiclesPhotoIsUsed() {
        healthyChain();
        vehicles.with(supplierVehicleId, new VehicleSource(referenceVehicleId, 6, null,
                true, true, false, false, SupplierVehicleState.Status.ACTIVE));

        assertThat(factory.buildSellableSnapshot(tripId).orElseThrow().vehicleImageId())
                .isEqualTo(referenceImageId);
    }

    @Test
    void anUnresolvedSupplierNameDegradesToNullButStaysSellable() {
        // The name is a label, not a gate — hiding a bookable trip because a label lookup failed would cost
        // revenue for a cosmetic problem.
        healthyChain();
        when(suppliers.supplier(supplierId)).thenReturn(Optional.empty());

        TransferLiveSnapshot snapshot = factory.buildSellableSnapshot(tripId).orElseThrow();

        assertThat(snapshot.supplierName()).isNull();
    }

    // ── Each broken link makes the trip unsellable ──────────────────────────────────

    @Test
    void anUnknownTripIsNotSellable() {
        healthyChain();

        assertThat(factory.buildSellableSnapshot(UUID.randomUUID())).isEmpty();
    }

    @Test
    void anInactiveTripIsNotSellable() {
        healthyChain();
        trips.with(tripId, new TripSource(supplierId, supplierVehicleId, startArea, targetArea,
                new BigDecimal("120.00"), Currency.USD, TripState.Status.INACTIVE));

        assertThat(factory.buildSellableSnapshot(tripId)).isEmpty();
    }

    @Test
    void aTripOnAnInactiveVehicleIsNotSellable() {
        healthyChain();
        vehicles.with(supplierVehicleId, new VehicleSource(referenceVehicleId, 6, vehicleImageId,
                true, true, false, false, SupplierVehicleState.Status.INACTIVE));

        assertThat(factory.buildSellableSnapshot(tripId)).isEmpty();
    }

    @Test
    void aTripUnderAnInactiveConfigIsNotSellable() {
        // Config deactivation is the supplier-wide kill switch — every trip must go dark with it.
        healthyChain();
        configs.with(supplierId, new ConfigSource(policy, 365, 48, Currency.USD,
                SupplierTransferConfigState.Status.INACTIVE));

        assertThat(factory.buildSellableSnapshot(tripId)).isEmpty();
    }

    @Test
    void aWithdrawnReferenceVehicleTakesTheTripOffSale() {
        // No reference = no make/model/category to show, and the model was withdrawn from the catalogue.
        healthyChain();
        when(transferRef.activeVehicle(referenceVehicleId)).thenReturn(Optional.empty());

        assertThat(factory.buildSellableSnapshot(tripId)).isEmpty();
    }

    @Test
    void aDeactivatedOrMissingAreaTakesTheTripOffSale() {
        healthyChain();
        when(geography.area(startArea)).thenReturn(Optional.of(new AreaInfo(startArea, "Airport", "Cairo", "Africa/Cairo", false)));
        assertThat(factory.buildSellableSnapshot(tripId)).isEmpty();

        when(geography.area(startArea)).thenReturn(Optional.of(new AreaInfo(startArea, "Airport", "Cairo", "Africa/Cairo", true)));
        when(geography.area(targetArea)).thenReturn(Optional.empty());
        assertThat(factory.buildSellableSnapshot(tripId)).isEmpty();
    }

    // ── The FX sort key ────────────────────────────────────────────────────────────

    @Test
    void aMissingRateEchoedUnconvertedIsStoredAsTheEurSortKey() {
        // Pins documented defect A5 (factory half): CurrencyConverter's best-effort contract returns the
        // amount UNCHANGED when a rate is missing — it never returns null for a present amount — so the null
        // check in the factory never fires and the raw USD figure is labeled EUR in the sort key, corrupting
        // cross-currency cheapest-first ordering. Pinned, not fixed: the fix is a converter contract change.
        healthyChain();
        when(currency.convert(new BigDecimal("120.00"), Currency.USD, Currency.EUR))
                .thenReturn(new BigDecimal("120.00")); // best-effort echo, as the real converter does

        TransferLiveSnapshot snapshot = factory.buildSellableSnapshot(tripId).orElseThrow();

        assertThat(snapshot.priceBase()).isEqualTo(Money.of(new BigDecimal("120.00"), Currency.EUR));
    }

    @Test
    void aNullConversionLeavesTheSortKeyEmptyRatherThanFailing(){
        // The guarded branch as written: if the gateway ever DID signal a missing rate with null, the trip
        // still goes on sale, just without a cross-currency sort key.
        healthyChain();
        when(currency.convert(any(), any(), any())).thenReturn(null);

        TransferLiveSnapshot snapshot = factory.buildSellableSnapshot(tripId).orElseThrow();

        assertThat(snapshot.priceBase()).isNull();
        assertThat(snapshot.price()).isEqualTo(Money.of(new BigDecimal("120.00"), Currency.USD));
    }
}
