package com.example.demo.transfers.internal.application.usecases.create;

import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * A stand-in for the supplier-transfer store. {@code findBySupplierId} returns the FIRST match — like the real
 * adapter it models "at most one transfer per supplier"; unlike the real database it will happily hold two rows
 * for one supplier, which is exactly the state the A1 creation race produces.
 */
class InMemorySupplierTransfers implements SupplierTransferRepository {

    private final List<SupplierTransfer> transfers = new ArrayList<>();

    @Override
    public SupplierTransfer save(SupplierTransfer supplierTransfer) {
        if (!transfers.contains(supplierTransfer)) {
            transfers.add(supplierTransfer);
        }
        return supplierTransfer;
    }

    @Override
    public Optional<SupplierTransfer> findBySupplierId(UUID supplierId) {
        return transfers.stream().filter(transfer -> supplierId.equals(supplierIdOf(transfer))).findFirst();
    }

    int count() {
        return transfers.size();
    }

    private static UUID supplierIdOf(SupplierTransfer transfer) {
        return (UUID) ReflectionTestUtils.getField(transfer, "supplierId");
    }
}
