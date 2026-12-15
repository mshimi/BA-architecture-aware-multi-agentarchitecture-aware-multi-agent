package com.example.demo.analytics.internal.infrastructure;

import com.example.demo.analytics.internal.domain.ExcursionVisit;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data store for {@link ExcursionVisit} — package-private. */
interface ExcursionVisitJpaRepository extends JpaRepository<ExcursionVisit, UUID> {

    long countByExcursionId(UUID excursionId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from ExcursionVisit v where v.viewedAt < :cutoff")
    int deleteByViewedAtBefore(java.time.Instant cutoff);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            "update ExcursionVisit v set v.userId = null where v.userId = :userId")
    int detachUser(UUID userId);
}
