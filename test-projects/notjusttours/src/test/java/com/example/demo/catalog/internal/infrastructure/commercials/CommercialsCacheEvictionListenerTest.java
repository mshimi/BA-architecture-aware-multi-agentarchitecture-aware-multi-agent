package com.example.demo.catalog.internal.infrastructure.commercials;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.ExcursionEvent;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * Unit test for the commercials cache eviction: a {@code CommercialsEvent.Changed} evicts exactly that excursion's
 * entry from the aggregates cache, and a context without cache infrastructure (or a missing cache) is tolerated.
 * Pure Mockito, no Spring context (the integration suite runs with {@code spring.cache.type=none}).
 */
class CommercialsCacheEvictionListenerTest {

    private final UUID excursionId = UUID.randomUUID();

    @Test
    void evictsTheChangedExcursionsEntry() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(CommercialsCaches.AGGREGATES)).thenReturn(cache);

        new CommercialsCacheEvictionListener(providerOf(cacheManager))
                .on(new CommercialsEvent.Changed(excursionId));

        verify(cache).evict(excursionId);
    }

    @Test
    void evictsOnAnExcursionPublishSoMakeLiveSeesAFreshAggregate() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(CommercialsCaches.AGGREGATES)).thenReturn(cache);

        new CommercialsCacheEvictionListener(providerOf(cacheManager))
                .on(new ExcursionEvent.ExcursionPublished(excursionId, "admin"));

        verify(cache).evict(excursionId);
    }

    @Test
    void anExcursionChangeClearsTheSlugIndexTooBecauseItMayBeAReSlug() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache aggregates = mock(Cache.class);
        Cache slugIds = mock(Cache.class);
        when(cacheManager.getCache(CommercialsCaches.AGGREGATES)).thenReturn(aggregates);
        when(cacheManager.getCache(CommercialsCaches.SLUG_IDS)).thenReturn(slugIds);

        new CommercialsCacheEvictionListener(providerOf(cacheManager))
                .on(new ExcursionEvent.ExcursionPublished(excursionId, "admin"));

        verify(aggregates).evict(excursionId);
        verify(slugIds).clear();
    }

    @Test
    void toleratesNoCacheManager() {
        Assertions.assertThatCode(() -> new CommercialsCacheEvictionListener(providerOf(null))
                        .on(new CommercialsEvent.Changed(excursionId)))
                .doesNotThrowAnyException();
    }

    @Test
    void toleratesAMissingCache() {
        CacheManager cacheManager = mock(CacheManager.class);
        when(cacheManager.getCache(CommercialsCaches.AGGREGATES)).thenReturn(null);

        Assertions.assertThatCode(() -> new CommercialsCacheEvictionListener(providerOf(cacheManager))
                        .on(new CommercialsEvent.Changed(excursionId)))
                .doesNotThrowAnyException();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<CacheManager> providerOf(CacheManager manager) {
        ObjectProvider<CacheManager> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(manager);
        return provider;
    }
}
