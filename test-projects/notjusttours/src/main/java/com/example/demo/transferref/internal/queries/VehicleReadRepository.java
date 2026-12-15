package com.example.demo.transferref.internal.queries;

import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.VehicleView;
import com.example.demo.transferref.internal.domain.vehicle.Vehicle;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only projections of {@link Vehicle} into the public {@link VehicleView} shapes (CQRS read side). The text
 * filter ({@code q} over make/model), the {@code active} tri-state and the {@code category} filter are applied in
 * the database, paging comes from the {@link Pageable}, and sorting from its {@code Sort}. Package-private — used
 * only by the queries handler.
 */
interface VehicleReadRepository extends Repository<Vehicle, UUID> {

    String ADMIN = "select new com.example.demo.transferref.VehicleView$Admin("
            + "v.id, v.make, v.model, v.category, v.imageId, v.active) from Vehicle v ";
    String SUPPLIER = "select new com.example.demo.transferref.VehicleView$Supplier("
            + "v.id, v.make, v.model, v.category, v.imageId) from Vehicle v ";
    String FILTER = "where (:q is null or lower(v.make) like :q or lower(v.model) like :q) "
            + "and (:active is null or v.active = :active) "
            + "and (:category is null or v.category = :category) ";
    String COUNT = "select count(v) from Vehicle v " + FILTER;

    @Query(value = ADMIN + FILTER, countQuery = COUNT)
    Page<VehicleView.Admin> searchAdmin(@Param("q") String q, @Param("active") Boolean active,
            @Param("category") VehicleCategory category, Pageable pageable);

    @Query(value = SUPPLIER + FILTER, countQuery = COUNT)
    Page<VehicleView.Supplier> searchSupplier(@Param("q") String q, @Param("active") Boolean active,
            @Param("category") VehicleCategory category, Pageable pageable);

    @Query(ADMIN + "where v.id = :id")
    Optional<VehicleView.Admin> findAdminById(@Param("id") UUID id);

    @Query(SUPPLIER + "where v.id = :id and v.active = true")
    Optional<VehicleView.Supplier> findActiveById(@Param("id") UUID id);
}
