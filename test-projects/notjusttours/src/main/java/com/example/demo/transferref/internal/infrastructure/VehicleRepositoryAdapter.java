package com.example.demo.transferref.internal.infrastructure;

import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.internal.domain.vehicle.Vehicle;
import com.example.demo.transferref.internal.domain.vehicle.VehicleRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link VehicleRepository} over {@link VehicleJpaRepository}. */
@Repository
class VehicleRepositoryAdapter implements VehicleRepository {

    private final VehicleJpaRepository jpa;

    VehicleRepositoryAdapter(VehicleJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Vehicle save(Vehicle vehicle) {
        return jpa.save(vehicle);
    }

    @Override
    public Optional<Vehicle> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsDuplicate(String make, String model, VehicleCategory category) {
        return jpa.existsByMakeIgnoreCaseAndModelIgnoreCaseAndCategory(make, model, category);
    }

    @Override
    public boolean existsDuplicateOfOther(UUID id, String make, String model) {
        return jpa.existsDuplicateOfOther(id, make, model);
    }
}
