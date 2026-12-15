package com.example.demo.catalog.internal.queries.views;

import java.util.UUID;

/**
 * A homepage-destination aggregate from the read side: how many currently-live excursions a city has. Produced by
 * grouping the {@code live_excursions} projection (joined to its parent {@code excursions} row) by {@code city_id} —
 * the projection itself carries no geography columns. The city's name / country / cover image are resolved
 * separately from the geography module by the storefront mapper.
 */
public record DestinationCount(UUID cityId, int excursionCount) {
}
