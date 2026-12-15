package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Caching layer over {@link ExcursionCommercialsRepositoryAdapter}: assembling an {@link ExcursionCommercials}
 * runs several queries, and the storefront reads a hot excursion's commercials on every quote, so the assembled
 * (read-only) aggregate is worth caching. Uses the house Spring-Cache + Caffeine pattern (same as {@code
 * excursionref} / {@code geography}): the aggregate cache lives in {@link CommercialsAggregateCache} (keyed by
 * excursion id — see there for why it is a separate bean), the slug entry point resolves through the cached
 * {@link CommercialsSlugIndex} first, and {@link CommercialsCacheEvictionListener} evicts after a write commits.
 * Marked {@code @Primary} so callers depending on {@link ExcursionCommercialsRepository} get the cached view.
 *
 * <p>Only present results are cached ({@code unless} skips an empty {@link Optional}). Freshness is bounded by the
 * shared Caffeine TTL (see {@code CacheConfig} / {@code application.properties}) plus immediate eviction on write;
 * a day-stale entry is harmless because the quote path re-checks every rule/schedule/stop-sale/offer window against
 * the requested date (the "as of today" assembly filter is only an optimisation).
 *
 * <p>The cached instance is shared, which is safe only while the aggregate is read-only. The write path therefore
 * loads through {@link #findByIdForEdit} — always a fresh, uncached instance — so management commands mutate their
 * own copy and never a concurrently-read cached one.
 */
@Component
@Primary
class CachingExcursionCommercialsRepository implements ExcursionCommercialsRepository {

    private final ExcursionCommercialsRepositoryAdapter delegate;
    private final CommercialsSlugIndex slugIndex;
    private final CommercialsAggregateCache aggregates;

    CachingExcursionCommercialsRepository(ExcursionCommercialsRepositoryAdapter delegate,
            CommercialsSlugIndex slugIndex, CommercialsAggregateCache aggregates) {
        this.delegate = delegate;
        this.slugIndex = slugIndex;
        this.aggregates = aggregates;
    }

    @Override
    public ExcursionCommercials save(ExcursionCommercials commercials) {
        // Eviction is not done here: the write use case publishes CommercialsEvent.Changed, which
        // CommercialsCacheEvictionListener consumes AFTER_COMMIT to drop just this excursion's entry.
        return delegate.save(commercials);
    }

    @Override
    public Optional<ExcursionCommercials> findById(UUID excursionId) {
        return aggregates.byId(excursionId);
    }

    /** The write-path load: always fresh and uncached (never a shared cached instance), so edits can mutate it. */
    @Override
    public Optional<ExcursionCommercials> findByIdForEdit(UUID excursionId) {
        return delegate.findByIdForEdit(excursionId);
    }

    /**
     * The slug path is the storefront's hottest read (booking quotes + cart pricing address by slug), so it is
     * two cached steps — slug → id ({@link CommercialsSlugIndex}), then the per-id aggregate cache — instead of
     * the delegate's full re-assembly. A warm quote runs zero of the six assembly queries.
     */
    @Override
    public Optional<ExcursionCommercials> findBySlug(String slug) {
        return slugIndex.idForSlug(slug).flatMap(aggregates::byId);
    }
}
