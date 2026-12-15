package com.example.demo.catalog.internal.infrastructure.commercials;

/**
 * Cache names for the commercials read side — same convention as {@code ExcursionRefCaches} / {@code GeographyCaches}
 * (a dotted, module-namespaced name per cache). Only one here: the assembled {@code ExcursionCommercials} aggregate,
 * cached per excursion id for the hot quoting path.
 */
final class CommercialsCaches {

    /** The assembled commercials aggregate, keyed by excursion id. */
    static final String AGGREGATES = "catalog.commercials.aggregates";

    /**
     * Canonical slug → excursion id, so the slug-addressed quoting path (the storefront's booking-quote and the
     * cart's pricing both quote by slug) reaches the per-id {@link #AGGREGATES} cache instead of re-assembling
     * the aggregate on every call. Misses are not cached (junk slugs must not crowd out real entries).
     */
    static final String SLUG_IDS = "catalog.commercials.slugIds";

    private CommercialsCaches() {}
}
