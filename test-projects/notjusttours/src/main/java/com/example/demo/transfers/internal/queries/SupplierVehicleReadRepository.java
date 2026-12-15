package com.example.demo.transfers.internal.queries;

import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicle;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only projections of {@link SupplierVehicle} into the flat {@link Row}, which the queries handler enriches
 * with the {@code transferref} make / model / category into a {@link TransferVehicleView}. The default list
 * ({@link #searchExcluding}) hides the given terminal state; {@link #searchByStatus} filters to an exact one.
 * {@link #findRefsByIds} resolves supplier-vehicle ids to their reference vehicle ids (for trip labels).
 * Package-private — used only by the queries handler.
 */
interface SupplierVehicleReadRepository extends Repository<SupplierVehicle, UUID> {

    String ROW = "select new com.example.demo.transfers.internal.queries.SupplierVehicleReadRepository$Row("
            + "sv.id, sv.vehicleId, sv.maxPax, sv.imageId, "
            + "sv.features.airConditioning, sv.features.wifi, sv.features.childSeat, sv.features.wheelchairAccessible, "
            + "sv.state.status) from SupplierVehicle sv ";

    @Query(value = ROW + "where sv.supplierId = :supplierId and sv.state.status = :status",
            countQuery = "select count(sv) from SupplierVehicle sv "
                    + "where sv.supplierId = :supplierId and sv.state.status = :status")
    Page<Row> searchByStatus(@Param("supplierId") UUID supplierId,
            @Param("status") SupplierVehicleState.Status status, Pageable pageable);

    @Query(value = ROW + "where sv.supplierId = :supplierId and sv.state.status <> :excluded",
            countQuery = "select count(sv) from SupplierVehicle sv "
                    + "where sv.supplierId = :supplierId and sv.state.status <> :excluded")
    Page<Row> searchExcluding(@Param("supplierId") UUID supplierId,
            @Param("excluded") SupplierVehicleState.Status excluded, Pageable pageable);

    @Query("select new com.example.demo.transfers.internal.queries.SupplierVehicleReadRepository$Ref("
            + "sv.id, sv.vehicleId, sv.imageId) from SupplierVehicle sv where sv.id in :ids")
    List<Ref> findRefsByIds(@Param("ids") Collection<UUID> ids);

    /** Flat projection of a supplier vehicle; make/model/category are resolved separately from {@code transferref}. */
    record Row(UUID id, UUID vehicleId, int maxPax, UUID imageId, boolean airConditioning, boolean wifi,
               boolean childSeat, boolean wheelchairAccessible, SupplierVehicleState.Status status) {
    }

    /**
     * A supplier-vehicle id → its {@code transferref} reference vehicle id plus its own cover image id (which may
     * be {@code null}, in which case the caller falls back to the reference vehicle's image).
     */
    record Ref(UUID id, UUID vehicleId, UUID imageId) {
    }
}
