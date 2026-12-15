package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.ExcursionRefEvent;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Evicts the excursionref read-side cache when a reference changes. Runs synchronously right after the write
 * commits ({@link TransactionPhase#AFTER_COMMIT}) — tight local read-your-writes, and (unlike an
 * {@code @ApplicationModuleListener}) it adds no event-publication rows. Each cache holds a single entry (the
 * full list), so a per-type {@code clear()} is the whole eviction. Both the catch-all {@code StateChanged} and
 * the {@code ContentChanged} events are handled, so the cache is invalidated no matter which fires.
 *
 * <p>The {@link CacheManager} is resolved lazily via {@link ObjectProvider}: in a context without cache
 * infrastructure (e.g. a sliced {@code @ApplicationModuleTest}) there is nothing to evict and this is a no-op.
 * Node-local only: this clears the cache on the instance that handled the write; other instances converge within
 * the cache TTL (see {@code CacheConfig}).
 */
@Component
class ExcursionRefCacheEvictionListener {

    private final ObjectProvider<CacheManager> cacheManager;

    ExcursionRefCacheEvictionListener(ObjectProvider<CacheManager> cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ExcursionRefEvent event) {
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) {
            return; // no cache configured (e.g. a sliced test) — nothing to evict
        }
        String cacheName = switch (event) {
            case ExcursionRefEvent.CategoryStateChanged e -> ExcursionRefCaches.CATEGORIES;
            case ExcursionRefEvent.CategoryContentChanged e -> ExcursionRefCaches.CATEGORIES;
            case ExcursionRefEvent.TagStateChanged e -> ExcursionRefCaches.TAGS;
            case ExcursionRefEvent.TagContentChanged e -> ExcursionRefCaches.TAGS;
            case ExcursionRefEvent.InfoItemStateChanged e -> ExcursionRefCaches.INFO_ITEMS;
            case ExcursionRefEvent.InfoItemContentChanged e -> ExcursionRefCaches.INFO_ITEMS;
            case ExcursionRefEvent.ReviewPointStateChanged e -> ExcursionRefCaches.REVIEW_POINTS;
            case ExcursionRefEvent.ReviewPointContentChanged e -> ExcursionRefCaches.REVIEW_POINTS;
            case ExcursionRefEvent.BookingFieldStateChanged e -> ExcursionRefCaches.BOOKING_FIELDS;
            case ExcursionRefEvent.BookingFieldContentChanged e -> ExcursionRefCaches.BOOKING_FIELDS;
            case ExcursionRefEvent.CategoriesReordered e -> ExcursionRefCaches.CATEGORIES;
            case ExcursionRefEvent.InfoItemsReordered e -> ExcursionRefCaches.INFO_ITEMS;
            case ExcursionRefEvent.ReviewPointsReordered e -> ExcursionRefCaches.REVIEW_POINTS;
        };
        Optional.ofNullable(manager.getCache(cacheName)).ifPresent(Cache::clear);
    }
}
