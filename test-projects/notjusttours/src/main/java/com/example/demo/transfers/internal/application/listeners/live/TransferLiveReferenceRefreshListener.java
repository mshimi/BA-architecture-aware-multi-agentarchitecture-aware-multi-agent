package com.example.demo.transfers.internal.application.listeners.live;

import com.example.demo.geography.GeographyEvent;
import com.example.demo.supplier.SupplierEvent;
import com.example.demo.transferref.TransferRefEvent;
import com.example.demo.transfers.internal.application.live.TransferLiveRecompute;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the {@code transfer_lives} projection's <strong>denormalized cross-module labels</strong> fresh. Because
 * the row stores resolved make/model/category and area names (there is no parent table to join), a rename in the
 * source module must be pushed into the affected live rows:
 *
 * <ul>
 *   <li><strong>{@code transferref} vehicle changed</strong> — a rename / re-image (or state change) of a
 *       reference vehicle recomputes every live trip whose supplier vehicle is based on it (refreshing make /
 *       model / category / image, or taking it off sale if the vehicle is no longer active).</li>
 *   <li><strong>{@code geography} area changed</strong> — a rename (or state change) of an area recomputes every
 *       live trip whose start or target is that area (refreshing the area name, or taking it off sale).</li>
 *   <li><strong>{@code supplier} profile changed</strong> — a company rename recomputes every live trip of that
 *       supplier (refreshing the denormalized {@code supplierName} — supplier F1).</li>
 * </ul>
 *
 * <p>These modules emit a single "state changed" event per change (activate / rename / deactivate), so the
 * recompute re-reads authoritative state and reconciles idempotently. Deactivations are also handled by the
 * existing reconciliation listeners (which deactivate the trips); acting on both is safe — the recompute converges.
 *
 * <p><strong>Subscribed per variant, not to the sealed families (B4):</strong> an
 * {@code @ApplicationModuleListener} on a whole event interface writes an {@code event_publication} row for
 * every variant, including the ones the old {@code default -> {}} branch dropped — a geography location
 * import minted one dead row here per imported location. Variants nobody handles (transfer extras, review
 * points; country / city / location / site changes) now never reach this module's registry at all.
 */
@Component
class TransferLiveReferenceRefreshListener {

    private final TransferLiveRecompute recompute;

    TransferLiveReferenceRefreshListener(TransferLiveRecompute recompute) {
        this.recompute = recompute;
    }

    @ApplicationModuleListener
    void on(TransferRefEvent.VehicleStateChanged event) {
        recompute.recomputeForReferenceVehicle(event.vehicleId(), reason(event));
    }

    @ApplicationModuleListener
    void on(TransferRefEvent.VehicleContentChanged event) {
        recompute.recomputeForReferenceVehicle(event.vehicleId(), reason(event));
    }

    @ApplicationModuleListener
    void on(GeographyEvent.AreaStateChanged event) {
        recompute.recomputeForArea(event.areaId(), reason(event));
    }

    @ApplicationModuleListener
    void on(SupplierEvent.ProfileUpdated event) {
        recompute.recomputeForSupplier(event.supplierId(), reason(event));
    }

    private static String reason(Object event) {
        return event.getClass().getSimpleName();
    }
}
