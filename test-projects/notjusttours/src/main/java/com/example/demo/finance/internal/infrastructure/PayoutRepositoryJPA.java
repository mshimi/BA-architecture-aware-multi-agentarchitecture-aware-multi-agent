package com.example.demo.finance.internal.infrastructure;

import com.example.demo.finance.internal.domain.revenue.Payout;
import com.example.demo.finance.internal.domain.revenue.PayoutRepository;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data's proxy as the {@link PayoutRepository} port's implementation — no hand-written adapter, the
 * same shape as {@link RevenueRepositoryJPA}. Declares nothing: everything the port asks for is derived or
 * inherited. Package-private on purpose — callers take the port.
 */
interface PayoutRepositoryJPA extends JpaRepository<Payout, UUID>, PayoutRepository {
}
