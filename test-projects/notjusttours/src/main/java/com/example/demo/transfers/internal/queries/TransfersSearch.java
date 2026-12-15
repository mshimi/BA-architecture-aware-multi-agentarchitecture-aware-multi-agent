package com.example.demo.transfers.internal.queries;

import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;

/**
 * Admin list criteria for the {@code transfers} read side, one nested record per list. Page/size are clamped by
 * the reader (page ≥ 0, size 1..100). The child lists take an optional exact {@code status} filter: when
 * {@code null} the terminal state is hidden (retired vehicles / removed trips), so an explicit
 * {@code status=RETIRED} / {@code status=REMOVED} is how an admin reviews them.
 */
public interface TransfersSearch {

    /** Supplier-transfer list (all suppliers who have a transfer). */
    record Transfers(int page, int size) {
    }

    /** Vehicles of one transfer. {@code status} null ⇒ every state except {@code RETIRED}. */
    record Vehicles(SupplierVehicleState.Status status, int page, int size) {
    }

    /** Trips of one transfer. {@code status} null ⇒ every state except {@code REMOVED}. */
    record Trips(TripState.Status status, int page, int size) {
    }
}
