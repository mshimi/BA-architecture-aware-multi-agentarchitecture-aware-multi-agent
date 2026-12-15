package com.example.demo.transfers.internal.application.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.application.live.TripLiveSourceRepository.TripSource;
import com.example.demo.transfers.internal.domain.live.TransferLive;
import com.example.demo.transfers.internal.domain.live.TransferLiveSnapshot;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The per-trip recompute decision point: mint / refresh / take off sale. Events arrive at-least-once and out of
 * order, so every path must be idempotent — and above all, a trip that is already LIVE must be <em>refreshed</em>,
 * never minted again. Two LIVE rows for one trip is the I1 race: from then on every quote and every later
 * recompute for that trip 500s on the "at most one LIVE row" lookup. The DB partial unique index is the last
 * line of defence; this is the application behavior that should make it unnecessary.
 */
class TransferLiveRecomputeServiceTest {

    private final UUID tripId = UUID.randomUUID();
    private final UUID supplierId = UUID.randomUUID();
    private final UUID supplierTransferId = UUID.randomUUID();
    private final UUID supplierVehicleId = UUID.randomUUID();

    private final InMemoryTransferLives lives = new InMemoryTransferLives();
    private final TransferLiveFactory factory = mock(TransferLiveFactory.class);
    private final InMemoryLiveSources.Trips trips = new InMemoryLiveSources.Trips();
    private final InMemoryLiveSources.Vehicles vehicles = new InMemoryLiveSources.Vehicles();
    private final InMemoryLiveSources.SupplierTransfers supplierTransfers =
            new InMemoryLiveSources.SupplierTransfers();

    private final TransferLiveRecomputeService service = new TransferLiveRecomputeService(
            lives, factory, trips, vehicles, supplierTransfers);

    private TransferLiveSnapshot snapshot(String supplierName) {
        return new TransferLiveSnapshot(
                supplierId, supplierName,
                supplierVehicleId, UUID.randomUUID(),
                "Toyota", "HiAce", VehicleCategory.VAN,
                6, null, VehicleFeatures.of(true, false, false, false),
                UUID.randomUUID(), "Airport", UUID.randomUUID(), "Old Town",
                Money.of(new BigDecimal("120.00"), Currency.USD),
                Money.of(new BigDecimal("110.40"), Currency.EUR),
                CancellationPolicy.defaults(), 365, 48, "Africa/Cairo");
    }

    private void sellable(UUID tripId, String supplierName) {
        when(factory.buildSellableSnapshot(tripId)).thenReturn(Optional.of(snapshot(supplierName)));
    }

    private void notSellable(UUID tripId) {
        when(factory.buildSellableSnapshot(tripId)).thenReturn(Optional.empty());
    }

    private TripSource activeTrip(UUID vehicleId) {
        return new TripSource(supplierId, vehicleId, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("120.00"), Currency.USD, TripState.Status.ACTIVE);
    }

    // ── recompute: mint / refresh / remove ─────────────────────────────────────────

    @Test
    void aSellableTripWithNoLiveRowGetsOneMinted() {
        sellable(tripId, "Cairo Cars");

        service.recompute(tripId, "test");

        assertThat(lives.liveCount(tripId)).isEqualTo(1);
    }

    @Test
    void recomputingAnAlreadyLiveTripRefreshesTheRowInsteadOfMintingASecond() {
        // THE duplicate-LIVE guard (I1): redelivered events and overlapping fan-outs hit this path all day;
        // minting instead of refreshing is what created the two-LIVE-rows race the DB index now backstops.
        sellable(tripId, "Cairo Cars");
        service.recompute(tripId, "first delivery");

        service.recompute(tripId, "redelivery of the same event");

        assertThat(lives.liveCount(tripId)).isEqualTo(1);
        assertThat(lives.all()).hasSize(1);
    }

    @Test
    void aRefreshCarriesTheNewSnapshotOntoTheExistingRow() {
        sellable(tripId, "Cairo Cars");
        service.recompute(tripId, "initial");
        sellable(tripId, "Cairo Cars & Co"); // the supplier renamed; same trip, same row

        service.recompute(tripId, "supplier renamed");

        TransferLive row = lives.all().get(0);
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(row, "supplierName"))
                .isEqualTo("Cairo Cars & Co");
    }

    @Test
    void aTripThatStoppedBeingSellableIsTakenOffSale() {
        sellable(tripId, "Cairo Cars");
        service.recompute(tripId, "went live");
        notSellable(tripId);

        service.recompute(tripId, "vehicle deactivated");

        assertThat(lives.liveCount(tripId)).isZero();
        assertThat(lives.all()).hasSize(1); // history row kept, not deleted
        assertThat(InMemoryTransferLives.stateOf(lives.all().get(0))).isEqualTo(TransferLiveState.REMOVED);
    }

    @Test
    void anUnsellableTripWithNoRowIsANoOp() {
        // Most reconciliation traffic lands here (the trip was never live); writing anything would turn the
        // at-least-once event stream into a write amplifier.
        notSellable(tripId);

        service.recompute(tripId, "never was live");

        assertThat(lives.all()).isEmpty();
        assertThat(lives.saves).isZero();
    }

    @Test
    void removingTwiceIsIdempotent() {
        sellable(tripId, "Cairo Cars");
        service.recompute(tripId, "live");
        service.remove(tripId, "removed");
        int savesAfterFirstRemove = lives.saves;

        service.remove(tripId, "redelivered removal");

        // findLive no longer matches, so the second removal must not touch the store at all
        assertThat(lives.saves).isEqualTo(savesAfterFirstRemove);
    }

    @Test
    void aTripCanGoLiveAgainWithAFreshRowAfterRemoval() {
        // Append-only history: LIVE → REMOVED → (new) LIVE. The old row stays as history; the new one is a
        // different surrogate row — which is why the LIVE lookup, not the row id, is the visibility predicate.
        sellable(tripId, "Cairo Cars");
        service.recompute(tripId, "live");
        notSellable(tripId);
        service.recompute(tripId, "off sale");
        sellable(tripId, "Cairo Cars");

        service.recompute(tripId, "back on sale");

        assertThat(lives.all()).hasSize(2);
        assertThat(lives.liveCount(tripId)).isEqualTo(1);
    }

    // ── Fan-outs ────────────────────────────────────────────────────────────────────

    @Test
    void aConfigLevelChangeResweepsOnlyTheSuppliersActiveTrips() {
        // The fan-out is keyed by the aggregate id on the event, mapped to the supplier, then to ACTIVE trips.
        // (Inactive/removed trips are excluded — which is exactly why the currency-change path must announce
        // them with per-trip TripRemoved events, see D1.)
        UUID activeTripId = UUID.randomUUID();
        UUID inactiveTripId = UUID.randomUUID();
        supplierTransfers.with(supplierTransferId, supplierId);
        trips.with(activeTripId, activeTrip(supplierVehicleId));
        trips.with(inactiveTripId, new TripSource(supplierId, supplierVehicleId, UUID.randomUUID(),
                UUID.randomUUID(), new BigDecimal("90.00"), Currency.USD, TripState.Status.INACTIVE));
        sellable(activeTripId, "Cairo Cars");
        notSellable(inactiveTripId);

        service.recomputeForSupplierTransfer(supplierTransferId, "config updated");

        assertThat(lives.liveCount(activeTripId)).isEqualTo(1);
        assertThat(lives.liveCount(inactiveTripId)).isZero();
    }

    @Test
    void anUnknownSupplierTransferFansOutToNothing() {
        service.recomputeForSupplierTransfer(UUID.randomUUID(), "stale event");

        assertThat(lives.saves).isZero();
    }

    @Test
    void aReferenceVehicleChangeReachesTripsThroughTheSuppliersVehicles() {
        // transferref events carry the REFERENCE vehicle id; the recompute must hop reference → supplier
        // vehicles → active trips. A miss on either hop leaves stale make/model on sale.
        UUID referenceVehicleId = UUID.randomUUID();
        vehicles.with(supplierVehicleId, new SupplierVehicleLiveSourceRepository.VehicleSource(
                referenceVehicleId, 6, null, true, false, false, false,
                com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState.Status.ACTIVE));
        trips.with(tripId, activeTrip(supplierVehicleId));
        sellable(tripId, "Cairo Cars");

        service.recomputeForReferenceVehicle(referenceVehicleId, "reference renamed");

        assertThat(lives.liveCount(tripId)).isEqualTo(1);
    }

    @Test
    void aReferenceVehicleNobodyUsesTouchesNothing() {
        service.recomputeForReferenceVehicle(UUID.randomUUID(), "unused reference");

        assertThat(lives.saves).isZero();
    }
}
