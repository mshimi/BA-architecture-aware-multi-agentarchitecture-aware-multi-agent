package com.example.demo.transfers.internal.infrastructure.repositories;

import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link SupplierTransfer}. Package-private — used only by the adapter. */
interface SupplierTransferJpaRepository extends JpaRepository<SupplierTransfer, UUID> {

    Optional<SupplierTransfer> findBySupplierId(UUID supplierId);
}
