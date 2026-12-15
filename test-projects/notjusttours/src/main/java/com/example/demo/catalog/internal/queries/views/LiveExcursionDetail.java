package com.example.demo.catalog.internal.queries.views;

/**
 * The full read model for a live storefront card: the whole parent {@link ExcursionRow} (all editorial /
 * classification / content fields) beside the {@link LiveExcursionRow} live projection (state, "from …" price,
 * social proof, lifecycle). Produced by {@code LiveExcursionViewJooqRepository} from a
 * {@code live_excursions ⋈ excursions} join, so the two always refer to the same excursion
 * ({@code live.excursionId().equals(excursion.id())}).
 */
public record LiveExcursionDetail(ExcursionRow excursion, LiveExcursionRow live) {
}
