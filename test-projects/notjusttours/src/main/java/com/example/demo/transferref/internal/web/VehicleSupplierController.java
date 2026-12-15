package com.example.demo.transferref.internal.web;

import com.example.demo.shared.Page;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferRefSearch;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.VehicleView;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier read API for transfer vehicles ({@code /api/supplier/vehicles}; ROLE_SUPPLIER). Read-only and limited
 * to <strong>active</strong> vehicles — the trimmed {@link VehicleView.Supplier} shape (no lifecycle flag).
 * Vehicles are global reference data (not supplier-owned), so no per-supplier scoping applies; an inactive or
 * unknown id is a {@code 404} (its existence is never disclosed).
 */
@RestController
@RequestMapping("/api/supplier/vehicles")
class VehicleSupplierController {

    private final TransferRefQueries queries;

    VehicleSupplierController(TransferRefQueries queries) {
        this.queries = queries;
    }

    /** Search active vehicles by {@code q} (make / model), filter by {@code category}, sort + paginate. */
    @GetMapping
    Page<VehicleView.Supplier> list(@RequestParam(value = "q", required = false) String query,
                                    @RequestParam(value = "category", required = false) VehicleCategory category,
                                    @RequestParam(value = "sort", required = false) TransferRefSearch.Vehicle.Sort sort,
                                    @RequestParam(value = "dir", defaultValue = "asc") String dir,
                                    @RequestParam(value = "page", defaultValue = "0") int page,
                                    @RequestParam(value = "size", defaultValue = "20") int size) {
        // active is forced to true by the query handler for supplier reads.
        return queries.searchActiveVehicles(new TransferRefSearch.Vehicle(
                query, Boolean.TRUE, category, sort, "desc".equalsIgnoreCase(dir), page, size));
    }

    @GetMapping("/{id}")
    ResponseEntity<VehicleView.Supplier> get(@PathVariable UUID id) {
        return queries.activeVehicle(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }
}
