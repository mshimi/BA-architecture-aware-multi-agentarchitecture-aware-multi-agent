package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * The catalog-internal implementation of the public {@link ExcursionCardQueries} port. Delegates to
 * {@link LiveExcursionQueries#getByExcursionId} (the {@code live_excursions ⋈ excursions} projection, filtered to the
 * live row) and maps the whole {@link ExcursionRow} down to the small {@link ExcursionCard} of display fields.
 *
 * <p>Cached with the house Spring-Cache + Caffeine pattern (same as {@code CachingExcursionCommercialsRepository}):
 * {@link #liveCard} is {@code @Cacheable}, keyed by excursion id, and {@link LiveCardCacheEvictionListener} evicts
 * that key after the excursion or its commercials change. An <em>empty</em> result is not cached
 * ({@code unless "#result == null"} — Spring unwraps the {@link Optional}, so an absent card counts as {@code null}),
 * so a not-live excursion is re-checked on every read: the moment it goes live its card appears, and the freshness
 * gate never serves a stale "still live" answer for one.
 */
@Component
class CachingExcursionCardQueries implements ExcursionCardQueries {

    private final LiveExcursionQueries live;

    CachingExcursionCardQueries(LiveExcursionQueries live) {
        this.live = live;
    }

    @Override
    @Cacheable(cacheNames = LiveCardCaches.CARDS, key = "#excursionId", unless = "#result == null")
    public Optional<ExcursionCard> liveCard(UUID excursionId) {
        return live.getByExcursionId(excursionId).map(detail -> toCard(detail.excursion()));
    }

    private static ExcursionCard toCard(ExcursionRow e) {
        return new ExcursionCard(e.id(), e.slug(), e.title(), mapType(e.type()), e.coverImageId(), e.cityId(),
                e.supplierId(), e.meetingPointDescription(), e.meetingPointAddress());
    }

    private static ExcursionType mapType(com.example.demo.catalog.internal.domain.excursion.ExcursionType type) {
        return switch (type) {
            case SHARED -> ExcursionType.SHARED;
            case PRIVATE -> ExcursionType.PRIVATE;
        };
    }
}
