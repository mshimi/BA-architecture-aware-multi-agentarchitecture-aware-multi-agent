package com.example.demo.transferref.internal.domain.vehicle;

import com.example.demo.transferref.VehicleCategory;
import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link Vehicle} aggregate. Implemented by an infrastructure adapter. */
public interface VehicleRepository {

    Vehicle save(Vehicle vehicle);

    Optional<Vehicle> findById(UUID id);

    /** Whether a vehicle with this (make, model, category) identity exists, case-insensitively (F2). */
    boolean existsDuplicate(String make, String model, VehicleCategory category);

    /**
     * Whether a vehicle <em>other than</em> {@code id} carries this (make, model) with {@code id}'s own
     * category — the rename-side duplicate check (the category is create-only, so it is read from the row
     * itself rather than passed in) (F2).
     */
    boolean existsDuplicateOfOther(UUID id, String make, String model);
}
