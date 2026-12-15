package com.example.demo.analytics.internal.infrastructure;

import com.example.demo.analytics.internal.domain.ExcursionVisit;
import com.example.demo.analytics.internal.domain.ExcursionVisitRepository;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link ExcursionVisitRepository} over Spring Data JPA. */
@Repository
class ExcursionVisitRepositoryAdapter implements ExcursionVisitRepository {

    private final ExcursionVisitJpaRepository jpa;

    ExcursionVisitRepositoryAdapter(ExcursionVisitJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ExcursionVisit save(ExcursionVisit visit) {
        return jpa.save(visit);
    }

    @Override
    public long countByExcursion(UUID excursionId) {
        return jpa.countByExcursionId(excursionId);
    }

    @Override
    public int deleteViewedBefore(java.time.Instant cutoff) {
        return jpa.deleteByViewedAtBefore(cutoff);
    }

    @Override
    public int detachUser(UUID userId) {
        return jpa.detachUser(userId);
    }
}
