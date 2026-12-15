package com.example.demo.catalog.internal.infrastructure.commercials;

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
 * Evicts a commercials aggregate from the cache when its excursion changes. Runs synchronously right after the
 * write commits ({@link TransactionPhase#AFTER_COMMIT}) — tight local read-your-writes, and (unlike an
 * {@code @ApplicationModuleListener}) it adds no event-publication rows. Same design as
 * {@code ExcursionRefCacheEvictionListener} / {@code GeographyCacheEvictionListener}; the one difference is that
 * this cache is keyed per excursion id, so it evicts just that entry ({@link Cache#evict}) rather than clearing the
 * whole cache — leaving the rest of the storefront cache warm.
 *
 * <p>It reacts to <strong>two</strong> event families, because the cached {@code ExcursionCommercials} aggregate
 * embeds a read-only view of the excursion:
 * <ul>
 *   <li>a {@link CommercialsEvent} — a price rule / schedule / offer / stop-sale / config write;</li>
 *   <li>an {@link ExcursionEvent} — <em>any</em> excursion change, including publish / unpublish. This matters:
 *       the aggregate carries the excursion's {@code isPublished} flag (and its transfer / children / cancellation
 *       policies), and going live reads it. Without evicting here, {@code MakeExcursionLiveUseCase} could load a
 *       stale, still-unpublished aggregate right after a publish and refuse to mint the live row.</li>
 * </ul>
 *
 * <p>The {@link CacheManager} is resolved lazily via {@link ObjectProvider}: in a context without cache
 * infrastructure (e.g. a sliced {@code @ApplicationModuleTest}) there is nothing to evict and this is a no-op.
 * Node-local only: it evicts on the instance that handled the write; other instances converge within the cache TTL
 * (see {@code CacheConfig}).
 */
@Component
class CommercialsCacheEvictionListener {

    private final ObjectProvider<CacheManager> cacheManager;

    CommercialsCacheEvictionListener(ObjectProvider<CacheManager> cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(CommercialsEvent event) {
        evict(event.excursionId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ExcursionEvent event) {
        evict(event.excursionId());
        // An excursion edit may be a re-slug; the slug→id index is keyed by slug (the event only carries the
        // id), so the whole — tiny — index is cleared rather than one entry. The aggregates stay warm.
        clearSlugIndex();
    }

    private void evict(UUID excursionId) {
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) {
            return; // no cache configured (e.g. a sliced test) — nothing to evict
        }
        Optional.ofNullable(manager.getCache(CommercialsCaches.AGGREGATES))
                .ifPresent(cache -> cache.evict(excursionId));
    }

    private void clearSlugIndex() {
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) {
            return;
        }
        Optional.ofNullable(manager.getCache(CommercialsCaches.SLUG_IDS)).ifPresent(Cache::clear);
    }
}
