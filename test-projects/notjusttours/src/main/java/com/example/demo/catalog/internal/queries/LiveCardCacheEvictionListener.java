package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.ExcursionEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Evicts a live-excursion card from the cache when its excursion changes. Runs synchronously right after the write
 * commits ({@link TransactionPhase#AFTER_COMMIT}) — tight local read-your-writes, and (unlike an
 * {@code @ApplicationModuleListener}) it adds no event-publication rows. Same design as
 * {@code CommercialsCacheEvictionListener}: the cache is keyed per excursion id, so it evicts just that entry
 * ({@link Cache#evict}) rather than clearing the whole cache.
 *
 * <p>It reacts to <strong>two</strong> event families, because the cached card is derived from both the excursion and
 * its sellability:
 * <ul>
 *   <li>an {@link ExcursionEvent} — <em>any</em> excursion change, including publish / unpublish (which flips whether
 *       a card exists at all) and content edits to the card's {@code title} / cover image / city;</li>
 *   <li>a {@link CommercialsEvent} — a price / stop-sale / offer write that can pull an excursion off sale, so a
 *       cached "still live" card must not outlive it.</li>
 * </ul>
 *
 * <p>The {@link CacheManager} is resolved lazily via {@link ObjectProvider}: in a context without cache infrastructure
 * (e.g. a sliced {@code @ApplicationModuleTest}, or {@code spring.cache.type=none} in tests) there is nothing to evict
 * and this is a no-op. Node-local only; other instances converge within the cache TTL.
 */
@Component
class LiveCardCacheEvictionListener {

    private final ObjectProvider<CacheManager> cacheManager;

    LiveCardCacheEvictionListener(ObjectProvider<CacheManager> cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ExcursionEvent event) {
        evict(event.excursionId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(CommercialsEvent event) {
        evict(event.excursionId());
    }

    private void evict(UUID excursionId) {
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) {
            return; // no cache configured (e.g. a sliced test) — nothing to evict
        }
        Optional.ofNullable(manager.getCache(LiveCardCaches.CARDS))
                .ifPresent(cache -> cache.evict(excursionId));
    }
}
