package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.internal.domain.suppliertransfer.Trip;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only projections of {@link Trip} into the flat {@link Row}, which the queries handler enriches with the
 * vehicle label and area names into a {@link TransferTripView}. The default list ({@link #searchExcluding}) hides
 * the given terminal state; {@link #searchByStatus} filters to an exact one. Package-private — used only by the
 * queries handler.
 */
interface TripReadRepository extends Repository<Trip, UUID> {

    String ROW = "select new com.example.demo.transfers.internal.queries.TripReadRepository$Row("
            + "t.id, t.vehicleId, t.startArea, t.targetArea, t.price.amount, t.price.currency, t.state.status) "
            + "from Trip t ";

    @Query(value = ROW + "where t.supplierId = :supplierId and t.state.status = :status",
            countQuery = "select count(t) from Trip t where t.supplierId = :supplierId and t.state.status = :status")
    Page<Row> searchByStatus(@Param("supplierId") UUID supplierId,
            @Param("status") TripState.Status status, Pageable pageable);

    @Query(value = ROW + "where t.supplierId = :supplierId and t.state.status <> :excluded",
            countQuery = "select count(t) from Trip t where t.supplierId = :supplierId and t.state.status <> :excluded")
    Page<Row> searchExcluding(@Param("supplierId") UUID supplierId,
            @Param("excluded") TripState.Status excluded, Pageable pageable);

    /** Flat projection of a trip; the vehicle label and area names are resolved separately. */
    record Row(UUID id, UUID vehicleId, UUID startArea, UUID targetArea, BigDecimal priceAmount,
               Currency priceCurrency, TripState.Status status) {
    }
}
