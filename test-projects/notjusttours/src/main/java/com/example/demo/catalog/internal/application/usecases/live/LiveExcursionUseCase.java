package com.example.demo.catalog.internal.application.usecases.live;

import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionException;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.shared.domain.Result;
import java.util.Optional;
import java.util.UUID;

/**
 * Base class for live-projection write use cases. Holds the {@link LiveExcursionRepository} and provides the
 * shared load / persist plumbing so concrete use cases only implement their command logic against a loaded
 * {@link LiveExcursion} row. Failures are always a {@link LiveExcursionException}.
 *
 * <p>The {@code live}-side counterpart of
 * {@link com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase} and
 * {@link com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase}. The projection is
 * a read model driven by catalog events, so — unlike the commercials base — it publishes no events of its own.
 *
 * @param <I> the command / input type the use case accepts
 * @param <S> the value returned on success
 *
 * <ul>
 *   <li>{@link #findLive(UUID)} finds the current live row (non-throwing); {@link #getLive(UUID)} loads it or
 *       throws {@link LiveExcursionException.LiveExcursionNotFound} when the excursion is not live;</li>
 *   <li>{@link #save(LiveExcursion)} persists a row; {@link #takeOffSale(UUID)} soft-removes the live one
 *       (state → REMOVED).</li>
 * </ul>
 */
public abstract class LiveExcursionUseCase<I, S> {

    private final LiveExcursionRepository repo;

    protected LiveExcursionUseCase(LiveExcursionRepository repo) {
        this.repo = repo;
    }

    /** Run the use case against the given input, returning a success value or a {@link LiveExcursionException}. */
    public abstract Result<S, LiveExcursionException> execute(I input);

    /** The excursion's current live projection, if it is live (non-throwing). */
    protected Optional<LiveExcursion> findLive(UUID excursionId) {
        return repo.findLive(excursionId);
    }

    /** Load the excursion's live projection, or throw {@link LiveExcursionException.LiveExcursionNotFound}. */
    protected LiveExcursion getLive(UUID excursionId) {
        return repo.findLive(excursionId)
                .orElseThrow(() -> new LiveExcursionException.LiveExcursionNotFound(excursionId));
    }

    /** Persist a projection row and return the saved instance. */
    protected LiveExcursion save(LiveExcursion liveExcursion) {
        return repo.save(liveExcursion);
    }

    /**
     * Take the excursion's live row off sale — soft-remove it (flip to {@code REMOVED}, stamp the time) when it is
     * live. Idempotent: a no-op when the excursion is not currently live.
     */
    protected void takeOffSale(UUID excursionId) {
        repo.findLive(excursionId).ifPresent(live -> {
            live.takeOffSale();
            repo.save(live);
        });
    }
}
