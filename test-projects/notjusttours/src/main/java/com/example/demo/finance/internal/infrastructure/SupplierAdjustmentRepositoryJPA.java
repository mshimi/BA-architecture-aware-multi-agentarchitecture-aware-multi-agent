package com.example.demo.finance.internal.infrastructure;

import com.example.demo.finance.internal.domain.supplier.SupplierAdjustment;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustmentRepository;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data's proxy as the {@link SupplierAdjustmentRepository} port's implementation — same shape as the
 * module's other repositories. Package-private on purpose — callers take the port.
 */
interface SupplierAdjustmentRepositoryJPA
        extends JpaRepository<SupplierAdjustment, UUID>, SupplierAdjustmentRepository {
}
