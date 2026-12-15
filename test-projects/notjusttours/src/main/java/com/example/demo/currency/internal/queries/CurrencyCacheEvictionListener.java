package com.example.demo.currency.internal.queries;

import com.example.demo.currency.CurrencyEvent;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Evicts the currency read cache when a currency changes. Runs <strong>synchronously</strong> right after the
 * write commits ({@link TransactionPhase#AFTER_COMMIT}), so an important change — a new base currency, an updated
 * exchange rate, an activation / sales toggle — is reflected on the very next read (read-your-writes). Unlike the
 * previous {@code @ApplicationModuleListener} it adds no {@code event_publication} rows and never runs on a
 * lagging async thread, so there is no window where a stale currency list is served after a change.
 *
 * <p>There is a single cache (the full currency list), so any {@link CurrencyEvent} clears it. The
 * {@link CacheManager} is resolved lazily via {@link ObjectProvider}: a context without cache infrastructure
 * (e.g. a sliced test under {@code spring.cache.type=none}) is a no-op. Node-local only — other instances
 * converge within the cache TTL (see {@code CacheConfig}). The frontend SSR cache is busted separately, and
 * asynchronously, by {@code CurrencyCacheRevalidationListener}.
 */
@Component
class CurrencyCacheEvictionListener {

    private final ObjectProvider<CacheManager> cacheManager;

    CurrencyCacheEvictionListener(ObjectProvider<CacheManager> cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(CurrencyEvent event) {
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) {
            return; // no cache configured (e.g. a sliced test) — nothing to evict
        }
        Optional.ofNullable(manager.getCache(CurrencyCaches.DETAILS)).ifPresent(Cache::clear);
    }
}
