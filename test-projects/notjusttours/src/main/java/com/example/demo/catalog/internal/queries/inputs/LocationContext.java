package com.example.demo.catalog.internal.queries.inputs;

import java.util.Set;
import java.util.UUID;

/**
 * The visitor's resolved geography context for <em>relevance ranking</em> of live excursions — derived from their
 * selected accommodation (see the {@code AccommodationContextResolver}). It carries the ids the live query scores
 * proximity against, most-specific first:
 *
 * <ul>
 *   <li>{@link #areaId} — the pickup area of the visitor's hotel (a transfer <em>from</em> here is the strongest
 *       signal); {@code null} when the accommodation is a city rather than a hotel;</li>
 *   <li>{@link #cityId} — the visitor's city (same-city excursions are reachable by self-transfer);</li>
 *   <li>{@link #nearbyCityIds} — cities considered "near" the visitor's (a weak signal); never {@code null}.</li>
 * </ul>
 *
 * <p>A {@code null} {@code LocationContext} passed to the query means "no personalization" — the ranking falls back
 * to the plain order.
 */
public record LocationContext(UUID areaId, UUID cityId, Set<UUID> nearbyCityIds) {

    public LocationContext {
        nearbyCityIds = nearbyCityIds == null ? Set.of() : Set.copyOf(nearbyCityIds);
    }
}
