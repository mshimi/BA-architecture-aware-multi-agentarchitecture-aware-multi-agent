package com.example.demo.transfers.internal.domain.suppliertransfer;

import static com.example.demo.transfers.internal.domain.suppliertransfer.TransferAggregateTestSupport.events;
import static com.example.demo.transfers.internal.domain.suppliertransfer.TransferAggregateTestSupport.lastRegisteredVehicleId;
import static com.example.demo.transfers.internal.domain.suppliertransfer.TransferAggregateTestSupport.tripIds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.TransfersEvent;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Registering trips and round trips on the aggregate, plus the currency-change consequences the existing
 * {@link SupplierTransferCurrencyChangeTest} does not cover (it counts the {@code TripRemoved} events; these
 * tests pin what happens to the aggregate <em>afterwards</em>).
 */
class SupplierTransferTripRegistrationTest {

    private final UUID supplierId = UUID.randomUUID();
    private final UUID areaA = UUID.randomUUID();
    private final UUID areaB = UUID.randomUUID();

    private SupplierTransfer transferIn(Currency currency) {
        return SupplierTransfer.create(supplierId, CancellationPolicy.defaults(), 365, 48, currency);
    }

    private static UUID activeVehicle(SupplierTransfer transfer) {
        transfer.registerVehicle(UUID.randomUUID(), 4, VehicleFeatures.of(true, false, false, false), id -> true);
        UUID vehicleId = lastRegisteredVehicleId(transfer);
        transfer.activateVehicle(vehicleId, id -> true);
        return vehicleId;
    }

    // ── registerTrip guards ─────────────────────────────────────────────────────────

    @Test
    void aTripNeedsAnActiveVehicleOfThisTransfer() {
        // The vehicle id is untrusted input from the API; accepting a foreign or draft vehicle would create a
        // priced offer nothing can drive.
        SupplierTransfer transfer = transferIn(Currency.EUR);
        transfer.registerVehicle(UUID.randomUUID(), 4, VehicleFeatures.of(false, false, false, false), id -> true);
        UUID draftVehicle = lastRegisteredVehicleId(transfer); // registered but never activated

        assertThatThrownBy(() -> transfer.registerTrip(draftVehicle, areaA, areaB, new BigDecimal("100.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> transfer.registerTrip(UUID.randomUUID(), areaA, areaB, new BigDecimal("100.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theSameRouteOnTheSameVehicleCannotBeRegisteredTwice() {
        // One selection = one offer; a duplicate would be two prices for the same journey with the winner
        // decided by row order — ambiguity the storefront must never see.
        SupplierTransfer transfer = transferIn(Currency.EUR);
        UUID vehicle = activeVehicle(transfer);
        transfer.registerTrip(vehicle, areaA, areaB, new BigDecimal("100.00"));

        assertThatThrownBy(() -> transfer.registerTrip(vehicle, areaA, areaB, new BigDecimal("150.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── registerRoundTrip ───────────────────────────────────────────────────────────

    @Test
    void aRoundTripRegistersBothLegsAtTheSamePrice() {
        SupplierTransfer transfer = transferIn(Currency.EUR);
        UUID vehicle = activeVehicle(transfer);

        transfer.registerRoundTrip(vehicle, areaA, areaB, new BigDecimal("100.00"));

        assertThat(events(transfer, TransfersEvent.TripRegistered.class)).hasSize(2);
        assertThat(tripIds(transfer)).hasSize(2);
    }

    @Test
    void aRoundTripWithinOneAreaIsMeaninglessAndRejected() {
        SupplierTransfer transfer = transferIn(Currency.EUR);
        UUID vehicle = activeVehicle(transfer);

        assertThatThrownBy(() -> transfer.registerRoundTrip(vehicle, areaA, areaA, new BigDecimal("100.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(events(transfer, TransfersEvent.TripRegistered.class)).isEmpty();
    }

    @Test
    void aRoundTripWhoseReturnLegDuplicatesLeavesTheOutboundLegBehind() {
        // The Javadoc's "succeed or fail together" holds only under the use case's transaction rollback: at
        // the domain level the outbound leg is added before the return leg's duplicate check throws. Pinned so
        // anyone calling the aggregate outside a transaction knows the aggregate is left half-updated.
        SupplierTransfer transfer = transferIn(Currency.EUR);
        UUID vehicle = activeVehicle(transfer);
        transfer.registerTrip(vehicle, areaB, areaA, new BigDecimal("80.00")); // pre-existing return route

        assertThatThrownBy(() -> transfer.registerRoundTrip(vehicle, areaA, areaB, new BigDecimal("100.00")))
                .isInstanceOf(IllegalArgumentException.class);

        // 1 pre-existing + the outbound leg that landed before the failure
        assertThat(tripIds(transfer)).hasSize(2);
    }

    // ── Currency change: what the aggregate looks like afterwards ──────────────────

    @Test
    void tripRemovalsAreAnnouncedBeforeTheConfigurationUpdate() {
        // Order matters downstream (D1): the projection reacts to ConfigurationUpdated by resweeping the
        // transfer's ACTIVE trips. If the per-trip removals arrived after it, a listener processing in order
        // could resweep first and still see the old rows.
        SupplierTransfer transfer = transferIn(Currency.USD);
        UUID vehicle = activeVehicle(transfer);
        transfer.registerTrip(vehicle, areaA, areaB, new BigDecimal("100.00"));

        transfer.updateConfiguration(CancellationPolicy.defaults(), 365, 48, Currency.EUR);

        List<Object> all = events(transfer);
        int lastRemoval = all.lastIndexOf(events(transfer, TransfersEvent.TripRemoved.class).get(0));
        int configUpdate = all.indexOf(events(transfer, TransfersEvent.ConfigurationUpdated.class).get(0));
        assertThat(lastRemoval).isLessThan(configUpdate);
    }

    @Test
    void removedTripsStayInTheLoadedAggregateAndStillBlockReRegistration() {
        // Pins current behavior around the D1/D2 removal: removeAll flips states but the Trip objects stay in
        // the in-memory collection, and duplicate detection ignores state — so re-offering the same route +
        // vehicle in the SAME session is rejected. Only a reload drops the REMOVED rows (@SQLRestriction) and
        // frees the selection. Callers re-pricing after a currency change must reload first.
        SupplierTransfer transfer = transferIn(Currency.USD);
        UUID vehicle = activeVehicle(transfer);
        transfer.registerTrip(vehicle, areaA, areaB, new BigDecimal("100.00"));
        transfer.updateConfiguration(CancellationPolicy.defaults(), 365, 48, Currency.EUR);

        assertThatThrownBy(() -> transfer.registerTrip(vehicle, areaA, areaB, new BigDecimal("90.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tripsRemovedByACurrencyChangeAreDeadNotDormant() {
        // The removal is terminal: nobody can "reactivate" a trip whose price lost its currency. Anything else
        // would put an old-currency price back on sale under a new-currency config.
        SupplierTransfer transfer = transferIn(Currency.USD);
        UUID vehicle = activeVehicle(transfer);
        transfer.registerTrip(vehicle, areaA, areaB, new BigDecimal("100.00"));
        UUID trip = tripIds(transfer).get(0);
        transfer.updateConfiguration(CancellationPolicy.defaults(), 365, 48, Currency.EUR);

        assertThatThrownBy(() -> transfer.activateTrip(trip)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void resettingTwiceRemovesTheTripsOnlyOnce() {
        // Deepens the D2 coverage (reset = currency change onto the EUR defaults): the first reset removes the
        // USD trips; the second starts from EUR-on-EUR and must not announce further removals — reset has to be
        // replay-safe because admins retry.
        SupplierTransfer transfer = transferIn(Currency.USD);
        UUID vehicle = activeVehicle(transfer);
        transfer.registerTrip(vehicle, areaA, areaB, new BigDecimal("100.00"));

        transfer.resetConfiguration();
        long afterFirst = events(transfer, TransfersEvent.TripRemoved.class).size();
        transfer.resetConfiguration();

        assertThat(afterFirst).isEqualTo(1);
        assertThat(events(transfer, TransfersEvent.TripRemoved.class)).hasSize(1);
        assertThat(events(transfer, TransfersEvent.ConfigurationReset.class)).hasSize(2);
    }

    @Test
    void aResetAnnouncesAResetNotAnUpdate() {
        // Pins the D2-adjacent event contract: resetConfiguration replaces the whole config entity and emits
        // ConfigurationReset — NOT ConfigurationUpdated. Any consumer keyed only on ConfigurationUpdated will
        // miss resets entirely; this pin keeps that asymmetry visible.
        SupplierTransfer transfer = transferIn(Currency.USD);

        transfer.resetConfiguration();

        assertThat(events(transfer, TransfersEvent.ConfigurationReset.class)).hasSize(1);
        assertThat(events(transfer, TransfersEvent.ConfigurationUpdated.class)).isEmpty();
    }
}
