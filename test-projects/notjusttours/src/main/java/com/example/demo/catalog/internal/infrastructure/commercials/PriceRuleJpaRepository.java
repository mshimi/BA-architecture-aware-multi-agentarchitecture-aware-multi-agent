package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link PriceRule}. Package-private — used only by the adapter. */
interface PriceRuleJpaRepository extends JpaRepository<PriceRule, UUID> {

    List<PriceRule> findByExcursionIdOrderByCreatedAtDesc(UUID excursionId);

    /**
     * The excursion's rules that are usable for quoting as of {@code today}: still active (not deactivated) and
     * whose departure and booking windows have not already ended (an open — {@code null} — end never expires).
     * Filtered in the query so spent / retired rules never leave the database. Newest first.
     */
    @Query("""
            select r from PriceRule r
            where r.excursionId = :excursionId
              and r.status = com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleStatus.ACTIVE
              and (r.departure.till is null or r.departure.till >= :today)
              and (r.booking.till is null or r.booking.till >= :today)
            order by r.createdAt desc
            """)
    List<PriceRule> findActiveCurrentByExcursion(@Param("excursionId") UUID excursionId,
            @Param("today") LocalDate today);
}
