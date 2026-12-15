package com.example.demo.catalog.internal.infrastructure.live;

import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.State;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link LiveExcursionRepository} over {@link LiveExcursionJpaRepository}. Each
 * projection row has its own surrogate primary key, so {@link #save} inserts a new row; {@link #findLive(UUID)}
 * resolves the excursion's current row through {@code findByExcursionIdAndState(..., LIVE)} (at most one).
 */
@Repository
class LiveExcursionRepositoryAdapter implements LiveExcursionRepository {

    private final LiveExcursionJpaRepository jpa;

    LiveExcursionRepositoryAdapter(LiveExcursionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public LiveExcursion save(LiveExcursion liveExcursion) {
        return jpa.save(liveExcursion);
    }

    @Override
    public Optional<LiveExcursion> findLive(UUID excursionId) {
        return jpa.findByExcursionIdAndState(excursionId, State.LIVE);
    }
}
