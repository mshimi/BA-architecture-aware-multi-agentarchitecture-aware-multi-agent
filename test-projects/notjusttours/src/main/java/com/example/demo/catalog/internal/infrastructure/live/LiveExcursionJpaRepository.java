package com.example.demo.catalog.internal.infrastructure.live;

import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.State;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data repository for {@link LiveExcursion} — keyed by the surrogate {@code id}. An excursion may have many
 * rows (one live plus its removed history), so the current row is found by {@code excursionId} + state.
 * Package-private — used only by the adapter.
 */
interface LiveExcursionJpaRepository extends JpaRepository<LiveExcursion, UUID> {

    /** The row for the given excursion in the given state — at most one for {@link State#LIVE}. */
    Optional<LiveExcursion> findByExcursionIdAndState(UUID excursionId, State state);
}
