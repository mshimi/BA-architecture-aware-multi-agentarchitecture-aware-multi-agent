package com.example.demo.transfers.internal.application.live;

import java.util.UUID;

/**
 * The projection-maintenance seam the {@code TransferLiveListener} calls to keep the {@code transfer_lives}
 * projection in step with the {@code transfers} domain. Every operation is <strong>id-only and idempotent</strong>
 * (it re-reads authoritative state), so at-least-once, out-of-order event delivery is safe. Mirrors the catalog
 * module's {@code LiveRecompute}.
 *
 * <p>All operations are implemented by {@code TransferLiveRecomputeService} — the {@code recompute…} family
 * assembles a trip's denormalized snapshot from the authoritative {@code SupplierTransfer} state plus
 * cross-module reads. (An earlier note here claimed only {@link #remove} existed; that slice landed long ago.)
 */
public interface TransferLiveRecompute {

    /**
     * Rebuild one trip's live row from current state: mint a fresh {@code LIVE} row (or refresh the existing one)
     * when the trip is sellable, or take it off sale when it is not.
     */
    void recompute(UUID tripId, String reason);

    /** Take one trip's live row off sale (soft-remove). Idempotent no-op if the trip is not currently live. */
    void remove(UUID tripId, String reason);

    /**
     * Resweep every trip of a supplier transfer — e.g. a config change moved the price / cancellation policy /
     * booking window for all of them.
     */
    void recomputeForSupplierTransfer(UUID supplierTransferId, String reason);

    /**
     * Resweep every active trip of a supplier — e.g. the supplier's company profile changed and the denormalized
     * {@code supplierName} on its live rows must be refreshed (supplier F1).
     */
    void recomputeForSupplier(UUID supplierId, String reason);

    /** Resweep every trip running on a supplier vehicle — e.g. its capacity / features / image changed. */
    void recomputeForVehicle(UUID supplierVehicleId, String reason);

    /**
     * Resweep every trip whose supplier vehicle is based on the given {@code transferref} reference vehicle — e.g.
     * that vehicle was renamed / re-imaged (refresh the make/model/image labels) or its state changed.
     */
    void recomputeForReferenceVehicle(UUID referenceVehicleId, String reason);

    /** Resweep every trip whose start or target is the given {@code geography} area — e.g. it was renamed. */
    void recomputeForArea(UUID areaId, String reason);
}
