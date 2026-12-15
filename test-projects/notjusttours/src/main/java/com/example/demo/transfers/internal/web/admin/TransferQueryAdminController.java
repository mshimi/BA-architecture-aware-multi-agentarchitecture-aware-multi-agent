package com.example.demo.transfers.internal.web.admin;

import com.example.demo.shared.Page;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
import com.example.demo.transfers.internal.queries.TransferTripView;
import com.example.demo.transfers.internal.queries.TransferVehicleView;
import com.example.demo.transfers.internal.queries.TransferView;
import com.example.demo.transfers.internal.queries.TransfersQueries;
import com.example.demo.transfers.internal.queries.TransfersSearch;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin read API for the {@code transfers} module ({@code /api/admin/transfers}; ROLE_ADMIN): the supplier-transfer
 * list + detail, and the paginated vehicles / trips sub-resource lists (each enriched with resolved labels). The
 * child lists take an optional exact {@code status} filter — omit it to hide the terminal state (retired vehicles /
 * removed trips). Writes live in the sibling {@code Transfer*Controller}s. The read models it returns
 * ({@link TransferView} etc.) are the query-side views owned by {@code internal.queries}.
 */
@RestController
@RequestMapping("/api/admin/transfers")
class TransferQueryAdminController {

    private final TransfersQueries queries;

    TransferQueryAdminController(TransfersQueries queries) {
        this.queries = queries;
    }

    @GetMapping
    Page<TransferView> list(@RequestParam(value = "page", defaultValue = "0") int page,
                            @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchTransfers(new TransfersSearch.Transfers(page, size));
    }

    @GetMapping("/{supplierId}")
    TransferView get(@PathVariable UUID supplierId) {
        return queries.transfer(supplierId)
                .orElseThrow(() -> new TransfersException.SupplierTransferNotFound(supplierId));
    }

    @GetMapping("/{supplierId}/vehicles")
    Page<TransferVehicleView> vehicles(@PathVariable UUID supplierId,
                                       @RequestParam(value = "status", required = false)
                                       SupplierVehicleState.Status status,
                                       @RequestParam(value = "page", defaultValue = "0") int page,
                                       @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchVehicles(supplierId, new TransfersSearch.Vehicles(status, page, size));
    }

    @GetMapping("/{supplierId}/trips")
    Page<TransferTripView> trips(@PathVariable UUID supplierId,
                                 @RequestParam(value = "status", required = false) TripState.Status status,
                                 @RequestParam(value = "page", defaultValue = "0") int page,
                                 @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchTrips(supplierId, new TransfersSearch.Trips(status, page, size));
    }
}
