package com.example.demo.catalog.internal.queries;

/**
 * Cache names for the live-excursion card read side — same convention as {@code CommercialsCaches} /
 * {@code GeographyCaches} (a dotted, module-namespaced name per cache). Only one here: the storefront card, cached
 * per excursion id for the hot cart-read path.
 */
final class LiveCardCaches {

    /** The live storefront card ({@code ExcursionCardQueries.ExcursionCard}), keyed by excursion id. */
    static final String CARDS = "catalog.live.cards";

    private LiveCardCaches() {}
}
