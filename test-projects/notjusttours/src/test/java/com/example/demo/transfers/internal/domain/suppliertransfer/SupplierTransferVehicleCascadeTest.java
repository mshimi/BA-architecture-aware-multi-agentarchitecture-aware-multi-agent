package com.example.demo.transfers.internal.domain.suppliertransfer;

import static com.example.demo.transfers.internal.domain.suppliertransfer.TransferAggregateTestSupport.events;
import static com.example.demo.transfers.internal.domain.suppliertransfer.TransferAggregateTestSupport.lastRegisteredVehicleId;
import static com.example.demo.transfers.internal.domain.suppliertransfer.TransferAggregateTestSupport.tripIds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.TransfersEvent;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The vehicle → trip cascades. A trip physically runs on a vehicle, so a vehicle going out of service must pull
 * its trips with it — and each pulled trip must announce itself with its own event, because the live projection
 * fans out per trip: a cascade that flips states silently leaves {@code transfer_lives} rows LIVE and publicly
 * bookable for journeys no vehicle will drive.
 */
class SupplierTransferVehicleCascadeTest {

    private final UUID supplierId = UUID.randomUUID();

    private SupplierTransfer transfer() {
        return SupplierTransfer.create(supplierId, CancellationPolicy.defaults(), 365, 48, Currency.EUR);
    }

    /** Register + activate a vehicle, returning its supplier-vehicle id (published only on its event). */
    private static UUID activeVehicle(SupplierTransfer transfer) {
        transfer.registerVehicle(UUID.randomUUID(), 4, VehicleFeatures.of(true, false, false, false), id -> true);
        UUID vehicleId = lastRegisteredVehicleId(transfer);
        transfer.activateVehicle(vehicleId, id -> true);
        return vehicleId;
    }

    private static UUID registerTrip(SupplierTransfer transfer, UUID vehicleId) {
        transfer.registerTrip(vehicleId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("100.00"));
        List<UUID> ids = tripIds(transfer);
        return ids.get(ids.size() - 1);
    }

    private static List<UUID> deactivatedTripIds(SupplierTransfer transfer) {
        return events(transfer, TransfersEvent.TripDeactivated.class).stream()
                .map(TransfersEvent.TripDeactivated::tripId).toList();
    }

    private static List<UUID> removedTripIds(SupplierTransfer transfer) {
        return events(transfer, TransfersEvent.TripRemoved.class).stream()
                .map(TransfersEvent.TripRemoved::tripId).toList();
    }

    // ── deactivateVehicle ───────────────────────────────────────────────────────────

    @Test
    void deactivatingAVehicleDeactivatesOnlyItsActiveTrips() {
        SupplierTransfer transfer = transfer();
        UUID vehicle = activeVehicle(transfer);
        UUID otherVehicle = activeVehicle(transfer);
        UUID activeOnVehicle = registerTrip(transfer, vehicle);
        UUID inactiveOnVehicle = registerTrip(transfer, vehicle); // stays INACTIVE — nothing to cascade
        UUID activeElsewhere = registerTrip(transfer, otherVehicle);
        transfer.activateTrip(activeOnVehicle);
        transfer.activateTrip(activeElsewhere);

        transfer.deactivateVehicle(vehicle);

        // Only the active trip on THIS vehicle is pulled; the inactive one has nothing to announce, and the
        // other vehicle's trip keeps selling. Over-cascading would take a healthy vehicle's product off sale.
        assertThat(deactivatedTripIds(transfer)).containsExactly(activeOnVehicle);
        assertThat(removedTripIds(transfer)).isEmpty();
        assertThat(inactiveOnVehicle).isNotIn(deactivatedTripIds(transfer));
    }

    @Test
    void deactivatingAVehicleAnnouncesTheVehicleBeforeItsTrips() {
        // Listeners keyed on VehicleDeactivated resweep that vehicle's trips; announcing the vehicle first
        // means the resweep already sees the trips' final states.
        SupplierTransfer transfer = transfer();
        UUID vehicle = activeVehicle(transfer);
        UUID trip = registerTrip(transfer, vehicle);
        transfer.activateTrip(trip);

        transfer.deactivateVehicle(vehicle);

        List<Object> all = events(transfer);
        int vehicleAt = all.indexOf(new TransfersEvent.VehicleDeactivated(supplierTransferId(all), vehicle));
        int tripAt = all.indexOf(new TransfersEvent.TripDeactivated(supplierTransferId(all), trip));
        assertThat(vehicleAt).isLessThan(tripAt);
    }

    private static UUID supplierTransferId(List<Object> all) {
        return all.stream().filter(TransfersEvent.class::isInstance).map(TransfersEvent.class::cast)
                .findFirst().orElseThrow().supplierTransferId();
    }

    // ── retireVehicle ───────────────────────────────────────────────────────────────

    @Test
    void retiringAVehicleRemovesAllItsTripsActiveOrNot() {
        // Retirement is permanent — even a currently-inactive trip can never run again on a retired vehicle,
        // so it is removed too (contrast deactivation, which only touches active trips).
        SupplierTransfer transfer = transfer();
        UUID vehicle = activeVehicle(transfer);
        UUID active = registerTrip(transfer, vehicle);
        UUID inactive = registerTrip(transfer, vehicle);
        transfer.activateTrip(active);

        transfer.retireVehicle(vehicle);

        assertThat(removedTripIds(transfer)).containsExactlyInAnyOrder(active, inactive);
        assertThat(events(transfer, TransfersEvent.VehicleRetired.class)).hasSize(1);
    }

    @Test
    void retiringAVehicleSkipsTripsAlreadyRemoved() {
        // A trip removed earlier must not raise a second TripRemoved — downstream consumers treat each event
        // as a removal to process, and double announcements would double the projection work (or worse, be
        // misread as a fresh removal of a re-minted row).
        SupplierTransfer transfer = transfer();
        UUID vehicle = activeVehicle(transfer);
        UUID removedFirst = registerTrip(transfer, vehicle);
        UUID stillThere = registerTrip(transfer, vehicle);
        transfer.removeTrip(removedFirst);

        transfer.retireVehicle(vehicle);

        assertThat(removedTripIds(transfer)).containsExactly(removedFirst, stillThere);
    }

    @Test
    void aRetiredVehicleCannotTakeNewTrips() {
        SupplierTransfer transfer = transfer();
        UUID vehicle = activeVehicle(transfer);
        transfer.retireVehicle(vehicle);

        assertThatThrownBy(() -> transfer.registerTrip(vehicle, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("50.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── Registration guards + event contract ───────────────────────────────────────

    @Test
    void registeringAVehicleAgainstADeadReferenceRegistersNothing() {
        SupplierTransfer transfer = transfer();

        assertThatThrownBy(() -> transfer.registerVehicle(UUID.randomUUID(), 4,
                VehicleFeatures.of(false, false, false, false), id -> false))
                .isInstanceOf(TransfersException.InvalidVehicle.class);

        assertThat(events(transfer, TransfersEvent.VehicleRegistered.class)).isEmpty();
    }

    @Test
    void aCascadedTripCanStillBeActivatedWhileItsVehicleIsDown() {
        // Pins documented defect D3: activateTrip skips the "trip's vehicle must be an active vehicle of this
        // transfer" invariant (it is only checked at registerTrip). After a vehicle deactivation cascades its
        // trips to INACTIVE, re-activating one is accepted — producing an "active" trip the live factory will
        // (correctly) refuse to put on sale, with no feedback to the caller. Pinned, not fixed.
        SupplierTransfer transfer = transfer();
        UUID vehicle = activeVehicle(transfer);
        UUID trip = registerTrip(transfer, vehicle);
        transfer.activateTrip(trip);
        transfer.deactivateVehicle(vehicle);

        transfer.activateTrip(trip);

        assertThat(events(transfer, TransfersEvent.TripActivated.class).stream()
                .map(TransfersEvent.TripActivated::tripId))
                .containsExactly(trip, trip);
    }

    @Test
    void tripRegisteredStillCarriesTheVehicleIdNotTheTripId() {
        // Pins documented defect D5: every other trip event carries the trip id; TripRegistered publishes the
        // vehicle id because Trips.addTrip never returns the minted id. Consumers cannot react to a specific
        // registered trip until the event record is changed. Pinned so the eventual contract change is loud.
        SupplierTransfer transfer = transfer();
        UUID vehicle = activeVehicle(transfer);
        UUID trip = registerTrip(transfer, vehicle);

        TransfersEvent.TripRegistered event = events(transfer, TransfersEvent.TripRegistered.class).get(0);
        assertThat(event.vehicleId()).isEqualTo(vehicle);
        assertThat(event.vehicleId()).isNotEqualTo(trip);
    }
}
