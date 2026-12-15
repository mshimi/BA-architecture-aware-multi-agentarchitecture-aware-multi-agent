package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * The cached canonical-slug → excursion-id index for the commercials read side. The storefront's slug-addressed
 * quoting (booking quotes, the cart's pricing, the public quote preview) used to re-load the whole excursion row
 * per call just to find the id; this resolves it with one id-only query, cached, so the quote path lands on the
 * per-id {@link CommercialsCaches#AGGREGATES} cache.
 *
 * <p>Misses are not cached ({@code unless} — an unknown slug must not crowd real entries out of the bounded
 * cache, and a just-published excursion must resolve immediately). {@link CommercialsCacheEvictionListener}
 * clears the index whenever an excursion changes (a re-slug is an excursion edit); staleness across nodes is
 * bounded by the shared Caffeine TTL, and a stale entry is harmless: it only redirects to the id cache, whose own
 * eviction keeps the priced data fresh.
 */
@Component
class CommercialsSlugIndex {

    private final ExcursionRepository excursions;

    CommercialsSlugIndex(ExcursionRepository excursions) {
        this.excursions = excursions;
    }

    /** The excursion id behind a canonical slug, cached; empty (uncached) when no excursion uses the slug. */
    @Cacheable(cacheNames = CommercialsCaches.SLUG_IDS, key = "#slug", unless = "#result == null")
    public Optional<UUID> idForSlug(String slug) {
        return excursions.findIdBySlug(slug);
    }
}
