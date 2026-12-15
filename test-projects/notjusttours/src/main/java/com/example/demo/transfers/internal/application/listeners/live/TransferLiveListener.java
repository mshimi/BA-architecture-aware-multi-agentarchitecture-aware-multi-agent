package com.example.demo.transfers.internal.application.listeners.live;

import com.example.demo.transfers.TransfersEvent;
import com.example.demo.transfers.internal.application.live.TransferLiveRecompute;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the {@code transfer_lives} projection in step with the {@code transfers} domain. A trip is the sellable
 * unit, so anything that changes a trip's bookability or its card snapshot drives a projection update:
 *
 * <ul>
 *   <li><strong>Trip lifecycle</strong> — {@code TripActivated} makes the trip live (build/refresh its row);
 *       {@code TripDeactivated} / {@code TripRemoved} take it off sale. (A trip is created inactive, so
 *       {@code TripRegistered} produces no live row — handled below as a no-op.)</li>
 *   <li><strong>Config changes</strong> — an update / reset / activate / deactivate of the transfer's config can
 *       move the cancellation policy, booking window or currency for <em>all</em> its trips, so they are reswept.</li>
 *   <li><strong>Vehicle snapshot changes</strong> — a max-pax / features / image change alters the card of every
 *       trip on that vehicle, so those are reswept.</li>
 * </ul>
 *
 * <p>Supplier / area / reference-vehicle <em>deactivations</em> reach the projection <strong>indirectly</strong>:
 * the existing reconciliation listeners already cascade them to {@code TripDeactivated}, which this listener turns
 * into a take-off-sale — so no cross-module listeners are needed here.
 *
 * <p>Events carry only ids; {@link TransferLiveRecompute} re-reads authoritative state, so delivery is idempotent
 * and reordering-safe. Reacts asynchronously in its own transaction after the source change commits.
 */
@Component
class TransferLiveListener {

    private final TransferLiveRecompute recompute;

    TransferLiveListener(TransferLiveRecompute recompute) {
        this.recompute = recompute;
    }

    @ApplicationModuleListener
    void on(TransfersEvent event) {
        String reason = event.getClass().getSimpleName();
        switch (event) {
            // ── Trip lifecycle ──
            case TransfersEvent.TripActivated e -> recompute.recompute(e.tripId(), reason);
            case TransfersEvent.TripDeactivated e -> recompute.remove(e.tripId(), reason);
            case TransfersEvent.TripRemoved e -> recompute.remove(e.tripId(), reason);

            // ── Config changes → resweep all the transfer's trips ──
            case TransfersEvent.ConfigurationUpdated e -> recompute.recomputeForSupplierTransfer(e.supplierTransferId(), reason);
            case TransfersEvent.ConfigurationReset e -> recompute.recomputeForSupplierTransfer(e.supplierTransferId(), reason);
            case TransfersEvent.ConfigurationActivated e -> recompute.recomputeForSupplierTransfer(e.supplierTransferId(), reason);
            case TransfersEvent.ConfigurationDeactivated e -> recompute.recomputeForSupplierTransfer(e.supplierTransferId(), reason);

            // ── Vehicle snapshot changes → resweep the trips on that vehicle ──
            case TransfersEvent.VehicleMaxPaxChanged e -> recompute.recomputeForVehicle(e.supplierVehicleId(), reason);
            case TransfersEvent.VehicleFeaturesUpdated e -> recompute.recomputeForVehicle(e.supplierVehicleId(), reason);
            case TransfersEvent.VehicleImageAssigned e -> recompute.recomputeForVehicle(e.supplierVehicleId(), reason);
            case TransfersEvent.VehicleImageRemoved e -> recompute.recomputeForVehicle(e.supplierVehicleId(), reason);

            // ── Everything else — no projection change ──
            // SupplierTransferCreated / VehicleRegistered / VehicleActivated: no live trip results directly.
            // VehicleDeactivated / VehicleRetired: already cascaded to TripDeactivated (handled above).
            // TripRegistered: the new trip is inactive, so no live row yet.
            default -> { /* no-op */ }
        }
    }
}
