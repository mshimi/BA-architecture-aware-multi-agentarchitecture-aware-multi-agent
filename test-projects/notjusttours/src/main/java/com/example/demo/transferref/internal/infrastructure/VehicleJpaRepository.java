package com.example.demo.transferref.internal.infrastructure;

import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.internal.domain.vehicle.Vehicle;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link Vehicle}. Package-private — used only by the adapter. */
interface VehicleJpaRepository extends JpaRepository<Vehicle, UUID> {

    boolean existsByMakeIgnoreCaseAndModelIgnoreCaseAndCategory(String make, String model, VehicleCategory category);

    /**
     * A duplicate of the row being renamed: another vehicle carrying the requested (make, model) with the
     * row's own category. The self-join reads the category from the row because the aggregate exposes no
     * accessors (the read side projects) and the category is create-only anyway (F2).
     */
    @Query("""
            select count(v) > 0 from Vehicle v, Vehicle self
            where self.id = :id and v.id <> :id
              and lower(v.make) = lower(:make) and lower(v.model) = lower(:model)
              and v.category = self.category
            """)
    boolean existsDuplicateOfOther(@Param("id") UUID id, @Param("make") String make, @Param("model") String model);
}
