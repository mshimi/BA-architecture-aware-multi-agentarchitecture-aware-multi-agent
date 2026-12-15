package com.example.demo.transfers.internal.domain.suppliertransfer;

import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link SupplierTransfer} aggregate. Implemented by an infrastructure adapter. */
public interface SupplierTransferRepository {

    SupplierTransfer save(SupplierTransfer supplierTransfer);

    Optional<SupplierTransfer> findBySupplierId(UUID supplierId);
}
