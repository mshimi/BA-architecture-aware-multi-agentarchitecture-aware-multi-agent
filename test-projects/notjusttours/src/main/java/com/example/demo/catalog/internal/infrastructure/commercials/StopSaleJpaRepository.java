package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link StopSale}. Package-private — used only by the adapter. */
interface StopSaleJpaRepository extends JpaRepository<StopSale, UUID> {

    List<StopSale> findByExcursionIdOrderByCreatedAtDesc(UUID excursionId);

    /**
     * The excursion's stop-sales still in force as of {@code today}: active (not deactivated) and with at least one
     * period that has not yet ended ({@code period_to >= today}). Filtered in the query so spent / retired
     * stop-sales never leave the database. Newest first.
     */
    @Query("""
            select ss from StopSale ss
            where ss.excursionId = :excursionId
              and ss.status = com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleStatus.ACTIVE
              and exists (select 1 from ss.periods p where p.to >= :today)
            order by ss.createdAt desc
            """)
    List<StopSale> findActiveCurrentByExcursion(@Param("excursionId") UUID excursionId,
            @Param("today") LocalDate today);
}
