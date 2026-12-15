package com.example.demo.finance.internal.infrastructure;

import com.example.demo.finance.internal.domain.revenue.Revenue;
import com.example.demo.finance.internal.domain.revenue.RevenueRepository;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * The only thing between the domain's {@link RevenueRepository} port and the database: extends
 * {@code JpaRepository} and implements the port at once, so Spring Data's proxy IS the implementation — no
 * hand-written adapter (the fulfilment module's {@code BookingRepositoryJPA} pattern). Declares nothing:
 * everything the port asks for is derived or inherited.
 *
 * <p>Package-private on purpose: nothing outside {@code infrastructure} may hold this type — callers take the
 * port.
 */
interface RevenueRepositoryJPA extends JpaRepository<Revenue, UUID>, RevenueRepository {
}
