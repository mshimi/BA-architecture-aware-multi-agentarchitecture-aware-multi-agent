package com.example.demo.transfers.internal.application.live;

import com.example.demo.transfers.internal.domain.live.TransferLive;
import com.example.demo.transfers.internal.domain.live.TransferLiveRepository;
import com.example.demo.transfers.internal.domain.live.TransferLiveSnapshot;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The {@link TransferLiveRecompute} implementation. Every operation is <strong>id-only and idempotent</strong>: it
 * re-reads the authoritative source via {@link TransferLiveFactory}, so at-least-once, out-of-order event delivery
 * is safe. The fan-out methods resolve the affected trip ids and delegate to {@link #recompute(UUID, String)} — the
 * single per-trip decision point (mint / refresh a {@code LIVE} row when sellable, take off sale when not).
 *
 * <p>Called from within a listener's (async, after-commit) transaction, so its writes commit with it.
 */
@Component
class TransferLiveRecomputeService implements TransferLiveRecompute {

    private final TransferLiveRepository liveTransfers;
    private final TransferLiveFactory factory;
    private final TripLiveSourceRepository trips;
    private final SupplierVehicleLiveSourceRepository vehicles;
    private final SupplierTransferLiveSourceRepository supplierTransfers;

    TransferLiveRecomputeService(TransferLiveRepository liveTransfers, TransferLiveFactory factory,
            TripLiveSourceRepository trips, SupplierVehicleLiveSourceRepository vehicles,
            SupplierTransferLiveSourceRepository supplierTransfers) {
        this.liveTransfers = liveTransfers;
        this.factory = factory;
        this.trips = trips;
        this.vehicles = vehicles;
        this.supplierTransfers = supplierTransfers;
    }

    @Override
    public void recompute(UUID tripId, String reason) {
        Optional<TransferLiveSnapshot> snapshot = factory.buildSellableSnapshot(tripId);
        if (snapshot.isEmpty()) {
            remove(tripId, reason); // no longer sellable — take the row off sale (no-op if there is none)
            return;
        }
        TransferLive live = liveTransfers.findLive(tripId)
                .map(existing -> refresh(existing, snapshot.get()))
                .orElseGet(() -> TransferLive.create(tripId, snapshot.get()));
        liveTransfers.save(live);
    }

    @Override
    public void remove(UUID tripId, String reason) {
        liveTransfers.findLive(tripId).ifPresent(live -> {
            live.takeOffSale();
            liveTransfers.save(live);
        });
    }

    @Override
    public void recomputeForSupplierTransfer(UUID supplierTransferId, String reason) {
        supplierTransfers.findSupplierId(supplierTransferId)
                .ifPresent(supplierId -> recomputeEach(trips.activeTripIdsBySupplier(supplierId), reason));
    }

    @Override
    public void recomputeForSupplier(UUID supplierId, String reason) {
        recomputeEach(trips.activeTripIdsBySupplier(supplierId), reason);
    }

    @Override
    public void recomputeForVehicle(UUID supplierVehicleId, String reason) {
        recomputeEach(trips.activeTripIdsByVehicle(supplierVehicleId), reason);
    }

    @Override
    public void recomputeForReferenceVehicle(UUID referenceVehicleId, String reason) {
        List<UUID> supplierVehicleIds = vehicles.supplierVehicleIdsByReference(referenceVehicleId);
        recomputeEach(trips.activeTripIdsByVehicles(supplierVehicleIds), reason);
    }

    @Override
    public void recomputeForArea(UUID areaId, String reason) {
        recomputeEach(trips.activeTripIdsByArea(areaId), reason);
    }

    private void recomputeEach(List<UUID> tripIds, String reason) {
        tripIds.forEach(tripId -> recompute(tripId, reason));
    }

    private static TransferLive refresh(TransferLive existing, TransferLiveSnapshot snapshot) {
        existing.refresh(snapshot);
        return existing;
    }
}
