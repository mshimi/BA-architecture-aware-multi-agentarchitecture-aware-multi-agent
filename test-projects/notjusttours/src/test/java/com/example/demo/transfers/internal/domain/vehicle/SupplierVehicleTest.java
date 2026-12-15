package com.example.demo.transfers.internal.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.transfers.TransfersException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The supplier-vehicle state machine and the {@link VehicleReferenceCheck} gate.
 *
 * <p>The reference check is the domain's only link to the {@code transferref} catalogue: a supplier vehicle may
 * only be registered against — and re-activated against — a reference vehicle that is still active there. It is a
 * functional port, so these tests pass plain lambdas.
 */
class SupplierVehicleTest {

    private final UUID id = UUID.randomUUID();
    private final UUID supplierId = UUID.randomUUID();
    private final UUID referenceVehicleId = UUID.randomUUID();

    private static VehicleFeatures noFeatures() {
        return VehicleFeatures.of(false, false, false, false);
    }

    private SupplierVehicle vehicle() {
        return SupplierVehicle.register(id, supplierId, referenceVehicleId, 4, noFeatures(), vehicleId -> true);
    }

    // ── Registration ────────────────────────────────────────────────────────────────

    @Test
    void aVehicleCannotBeRegisteredAgainstAnInactiveReferenceVehicle() {
        // The reference vehicle supplies the storefront's make/model/category; registering against a dead
        // reference would create a fleet entry that can never be shown or sold.
        assertThatThrownBy(() -> SupplierVehicle.register(id, supplierId, referenceVehicleId, 4, noFeatures(),
                vehicleId -> false))
                .isInstanceOf(TransfersException.InvalidVehicle.class);
    }

    @Test
    void theReferenceCheckReceivesTheReferenceVehicleId() {
        // The gate must be asked about the transferref id, not the supplier vehicle's own identity.
        SupplierVehicle.register(id, supplierId, referenceVehicleId, 4, noFeatures(), vehicleId -> {
            assertThat(vehicleId).isEqualTo(referenceVehicleId);
            return true;
        });
    }

    @Test
    void aFreshlyRegisteredVehicleIsADraftNotYetBookable() {
        // DRAFT keeps a half-set-up vehicle out of hasValidVehicle, so trips cannot be attached to it yet.
        assertThat(vehicle().isActive()).isFalse();
    }

    @Test
    void capacityMustSeatAtLeastOnePassenger() {
        assertThatThrownBy(() -> SupplierVehicle.register(id, supplierId, referenceVehicleId, 0, noFeatures(),
                vehicleId -> true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── Activation gate ─────────────────────────────────────────────────────────────

    @Test
    void activationReChecksTheReferenceVehicle() {
        // The reference may have been retired since registration; activation must not trust the old check —
        // otherwise a vehicle based on a withdrawn model goes on sale.
        SupplierVehicle vehicle = vehicle();

        assertThatThrownBy(() -> vehicle.activate(vehicleId -> false))
                .isInstanceOf(TransfersException.InvalidVehicle.class);
        assertThat(vehicle.isActive()).isFalse(); // the failed activation must not half-apply
    }

    @Test
    void activationSucceedsWhileTheReferenceIsStillActive() {
        SupplierVehicle vehicle = vehicle();

        vehicle.activate(vehicleId -> true);

        assertThat(vehicle.isActive()).isTrue();
    }

    @Test
    void deactivationTakesTheVehicleOutOfService() {
        SupplierVehicle vehicle = vehicle();
        vehicle.activate(vehicleId -> true);

        vehicle.deactivate();

        assertThat(vehicle.isActive()).isFalse();
    }

    @Test
    void aRetiredVehicleCanStillBeActivatedInTheSameSession() {
        // Pins documented defect D4: unlike TripState, SupplierVehicleState has no terminal-state guard, so
        // RETIRED → ACTIVE is representable. It stays latent only because @SQLRestriction filters retired rows
        // out of freshly loaded aggregates — within one persistence context a retire-then-activate silently
        // resurrects the vehicle. Do not "fix" this here; the test documents today's behavior.
        SupplierVehicle vehicle = vehicle();
        vehicle.retire();

        vehicle.activate(vehicleId -> true);

        assertThat(vehicle.isActive()).isTrue();
    }

    // ── Editable attributes ─────────────────────────────────────────────────────────

    @Test
    void assigningAnImageReturnsTheDisplacedOneForMediaCleanup() {
        // The returned id is what lets the caller delete the now-orphaned file; losing it leaks storage.
        SupplierVehicle vehicle = vehicle();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        assertThat(vehicle.assignImage(first)).isNull();
        assertThat(vehicle.assignImage(second)).isEqualTo(first);
        assertThat(vehicle.removeImage()).isEqualTo(second);
        assertThat(vehicle.removeImage()).isNull(); // nothing left to displace
    }

    @Test
    void capacityChangesAreBoundTheSameWayAsRegistration() {
        SupplierVehicle vehicle = vehicle();

        assertThatThrownBy(() -> vehicle.changeMaxPax(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
