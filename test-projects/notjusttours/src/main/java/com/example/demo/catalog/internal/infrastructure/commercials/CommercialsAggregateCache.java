package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * The {@code @Cacheable} home of the assembled commercials aggregate, keyed by excursion id. A dedicated bean —
 * not a method on {@link CachingExcursionCommercialsRepository} — so both of that repository's read entry points
 * (by id, and by slug via {@link CommercialsSlugIndex}) reach the cache interceptor through a real bean
 * reference. The previous shape (findBySlug calling the repository's own {@code @Cacheable} findById through an
 * injected self-reference) silently resolved the self-reference to the raw assembling adapter — Spring excludes
 * self-references from by-type candidate resolution — so the cache never engaged and every quote re-assembled.
 *
 * <p>Read-only shared instances; the write path loads fresh via {@code findByIdForEdit}, and
 * {@link CommercialsCacheEvictionListener} evicts an entry after any excursion / commercials write commits.
 */
@Component
class CommercialsAggregateCache {

    private final ExcursionCommercialsRepositoryAdapter delegate;

    CommercialsAggregateCache(ExcursionCommercialsRepositoryAdapter delegate) {
        this.delegate = delegate;
    }

    /** The assembled (read-only) aggregate for {@code excursionId}, cached; misses are not cached. */
    @Cacheable(cacheNames = CommercialsCaches.AGGREGATES, key = "#excursionId", unless = "#result == null")
    public Optional<ExcursionCommercials> byId(UUID excursionId) {
        return delegate.findById(excursionId);
    }
}
