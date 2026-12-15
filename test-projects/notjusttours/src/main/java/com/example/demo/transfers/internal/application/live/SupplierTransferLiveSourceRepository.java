package com.example.demo.transfers.internal.application.live;

import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Source read the recompute uses over {@link SupplierTransfer}: maps a config event's aggregate id
 * ({@code supplierTransferId}) to the owning {@code supplierId}, so the transfer's trips (keyed by supplier id) can
 * be found and reswept. Package-private — used only by the live recompute in this package.
 */
interface SupplierTransferLiveSourceRepository extends Repository<SupplierTransfer, UUID> {

    @Query("select st.supplierId from SupplierTransfer st where st.id = :supplierTransferId")
    Optional<UUID> findSupplierId(@Param("supplierTransferId") UUID supplierTransferId);
}
