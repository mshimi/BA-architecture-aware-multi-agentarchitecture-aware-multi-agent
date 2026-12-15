package com.example.demo.finance.internal.infrastructure;

import com.example.demo.finance.internal.domain.cost.Cost;
import com.example.demo.finance.internal.domain.cost.CostRepository;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data's proxy as the {@link CostRepository} port's implementation — no hand-written adapter, the
 * same shape as {@link RevenueRepositoryJPA}. Declares nothing: everything the port asks for is derived or
 * inherited. Package-private on purpose — callers take the port.
 */
interface CostRepositoryJPA extends JpaRepository<Cost, UUID>, CostRepository {
}
