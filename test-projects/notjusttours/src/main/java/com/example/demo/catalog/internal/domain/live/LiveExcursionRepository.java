package com.example.demo.catalog.internal.domain.live;

import java.util.Optional;
import java.util.UUID;

/**
 * Write/read port for the {@link LiveExcursion} projection. Going live saves a new row; taking off sale flips the
 * current live row ({@link LiveExcursion#takeOffSale()}, then {@link #save}). An excursion may have many rows — at
 * most one {@link State#LIVE} plus its {@link State#REMOVED} history — so reads target the live one. Implemented by
 * an infrastructure adapter over the {@code live_excursions} table.
 *
 * <p>Deliberately just those two methods. This is the <em>write</em> port — everything the storefront reads goes
 * through the jOOQ {@code LiveExcursionQueries} against the same table, so adding finder methods here would only
 * create a second, slower way to ask the same questions.
 */
public interface LiveExcursionRepository {

    /** Persist a projection row (each has its own surrogate id); returns the saved projection. */
    LiveExcursion save(LiveExcursion liveExcursion);

    /** The current {@link State#LIVE} projection for the given excursion, or empty when it is not live. */
    Optional<LiveExcursion> findLive(UUID excursionId);
}