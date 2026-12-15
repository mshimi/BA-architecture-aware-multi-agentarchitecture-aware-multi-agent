package com.example.demo.finance.internal.infrastructure;

import com.example.demo.finance.internal.domain.cost.SupplierPayment;
import com.example.demo.finance.internal.domain.cost.SupplierPaymentRepository;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data's proxy as the {@link SupplierPaymentRepository} port's implementation — same shape as the
 * module's other repositories. Package-private on purpose — callers take the port.
 */
interface SupplierPaymentRepositoryJPA extends JpaRepository<SupplierPayment, UUID>, SupplierPaymentRepository {
}
