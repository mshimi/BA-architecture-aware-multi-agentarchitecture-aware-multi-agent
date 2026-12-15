package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferConfigState;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only projections of {@link SupplierTransfer} (joined with its config) into the flat {@link Row}, which the
 * queries handler enriches with the supplier name into a {@link TransferView}. The derived counts are read from
 * the aggregate's persisted metric columns. Package-private — used only by the queries handler.
 */
interface SupplierTransferReadRepository extends Repository<SupplierTransfer, UUID> {

    String ROW = "select new com.example.demo.transfers.internal.queries.SupplierTransferReadRepository$Row("
            + "st.supplierId, st.activeVehicleCount, st.activeTripCount, st.coveredAreaCount, "
            + "c.cancellationPolicy, c.horizonDays, c.releaseHours, c.currency, c.state.status) "
            + "from SupplierTransfer st join st.config c ";

    String COUNT = "select count(st) from SupplierTransfer st join st.config c";

    @Query(value = ROW, countQuery = COUNT)
    Page<Row> search(Pageable pageable);

    @Query(ROW + "where st.supplierId = :supplierId")
    Optional<Row> findBySupplier(@Param("supplierId") UUID supplierId);

    /** Flat projection of a supplier transfer + its config; the supplier name is resolved separately. */
    record Row(UUID supplierId, int activeVehicleCount, int activeTripCount, int coveredAreaCount,
               CancellationPolicy cancellationPolicy, int horizonDays, int releaseHours, Currency currency,
               SupplierTransferConfigState.Status configStatus) {
    }
}
