package com.example.demo.favorites.internal.queries;

import com.example.demo.favorites.FavoriteEvent;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Evicts a visitor's cached liked-excursion slugs the moment they like or unlike an excursion (or when a guest's
 * likes are merged onto their account). Runs synchronously right after the write commits
 * ({@link TransactionPhase#AFTER_COMMIT}) — tight local read-your-writes (the very next {@code likedExcursionSlugs}
 * re-queries), and (unlike an {@code @ApplicationModuleListener}) it adds no event-publication rows. Only the
 * affected user's entry is evicted, keyed by {@code userId}; both like ({@code liked = true}) and unlike
 * ({@code liked = false}) fire the same {@link FavoriteEvent.StateChanged}, so either invalidates.
 *
 * <p>The {@link CacheManager} is resolved lazily via {@link ObjectProvider}: in a context without cache
 * infrastructure (e.g. a sliced {@code @ApplicationModuleTest}) there is nothing to evict and this is a no-op.
 * Node-local only: this clears the entry on the instance that handled the write; other instances converge within
 * the cache TTL (see {@code CacheConfig}).
 */
@Component
class FavoriteExcursionCacheEvictionListener {

    private final ObjectProvider<CacheManager> cacheManager;

    FavoriteExcursionCacheEvictionListener(ObjectProvider<CacheManager> cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(FavoriteEvent.StateChanged event) {
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) {
            return; // no cache configured (e.g. a sliced test) — nothing to evict
        }
        Optional.ofNullable(manager.getCache(FavoriteExcursionCache.LIKED_EXCURSIONS))
                .ifPresent(cache -> cache.evict(event.userId()));
    }
}
