package com.example.demo.transfers.internal.infrastructure.repositories;

import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link SupplierTransferRepository} over {@link SupplierTransferJpaRepository}. */
@Repository
class SupplierTransferRepositoryAdapter implements SupplierTransferRepository {

    private final SupplierTransferJpaRepository jpa;

    SupplierTransferRepositoryAdapter(SupplierTransferJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public SupplierTransfer save(SupplierTransfer supplierTransfer) {
        return jpa.save(supplierTransfer);
    }

    @Override
    public Optional<SupplierTransfer> findBySupplierId(UUID supplierId) {
        return jpa.findBySupplierId(supplierId);
    }
}
