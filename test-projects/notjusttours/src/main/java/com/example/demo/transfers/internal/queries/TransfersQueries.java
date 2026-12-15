package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.Page;
import java.util.Optional;
import java.util.UUID;

/**
 * The admin read API for the {@code transfers} module (one queries reader per module). Serves the supplier-transfer
 * list + detail, and the two big owned collections (vehicles, trips) as their own paginated sub-resource lists. An
 * implementation lives under {@code internal/queries}.
 */
public interface TransfersQueries {

    /** Admin list of supplier transfers (supplier name + derived counts + config status), paginated. */
    Page<TransferView> searchTransfers(TransfersSearch.Transfers criteria);

    /** Full admin detail of one supplier's transfer, by {@code supplierId}. */
    Optional<TransferView> transfer(UUID supplierId);

    /** Admin list of one transfer's vehicles (enriched with make/model/category), filtered + paginated. */
    Page<TransferVehicleView> searchVehicles(UUID supplierId, TransfersSearch.Vehicles criteria);

    /** Admin list of one transfer's trips (enriched with vehicle label + area names), filtered + paginated. */
    Page<TransferTripView> searchTrips(UUID supplierId, TransfersSearch.Trips criteria);
}
