package com.example.demo.excursionref.internal.queries;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.excursionref.ExcursionRefEvent;
import com.example.demo.excursionref.InfoType;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * Unit test for the read-side cache eviction: every excursionref event — the catch-all {@code StateChanged} and
 * the granular {@code ContentChanged}, for all five aggregates — clears exactly its own type's cache, and a
 * context without cache infrastructure is tolerated. Pure Mockito, no Spring context (the integration suite runs
 * with {@code spring.cache.type=none}).
 */
class ExcursionRefCacheEvictionListenerTest {

    private final UUID id = UUID.randomUUID();

    @Test
    void everyEventClearsItsAggregateCache() {
        assertClears(new ExcursionRefEvent.CategoryStateChanged(id), ExcursionRefCaches.CATEGORIES);
        assertClears(new ExcursionRefEvent.CategoryContentChanged(id), ExcursionRefCaches.CATEGORIES);
        assertClears(new ExcursionRefEvent.TagStateChanged(id), ExcursionRefCaches.TAGS);
        assertClears(new ExcursionRefEvent.TagContentChanged(id), ExcursionRefCaches.TAGS);
        assertClears(new ExcursionRefEvent.InfoItemStateChanged(id), ExcursionRefCaches.INFO_ITEMS);
        assertClears(new ExcursionRefEvent.InfoItemContentChanged(id), ExcursionRefCaches.INFO_ITEMS);
        assertClears(new ExcursionRefEvent.ReviewPointStateChanged(id), ExcursionRefCaches.REVIEW_POINTS);
        assertClears(new ExcursionRefEvent.ReviewPointContentChanged(id), ExcursionRefCaches.REVIEW_POINTS);
        assertClears(new ExcursionRefEvent.BookingFieldStateChanged(id), ExcursionRefCaches.BOOKING_FIELDS);
        assertClears(new ExcursionRefEvent.BookingFieldContentChanged(id), ExcursionRefCaches.BOOKING_FIELDS);
        // the batch reorders — one event for a whole list, one clear
        assertClears(new ExcursionRefEvent.CategoriesReordered(), ExcursionRefCaches.CATEGORIES);
        assertClears(new ExcursionRefEvent.InfoItemsReordered(InfoType.INCLUSION), ExcursionRefCaches.INFO_ITEMS);
        assertClears(new ExcursionRefEvent.ReviewPointsReordered(), ExcursionRefCaches.REVIEW_POINTS);
    }

    @Test
    void toleratesNoCacheManager() {
        Assertions.assertThatCode(() -> new ExcursionRefCacheEvictionListener(providerOf(null))
                        .on(new ExcursionRefEvent.CategoryStateChanged(id)))
                .doesNotThrowAnyException();
    }

    @Test
    void toleratesAMissingCache() {
        CacheManager cacheManager = mock(CacheManager.class);
        when(cacheManager.getCache(ExcursionRefCaches.CATEGORIES)).thenReturn(null);

        Assertions.assertThatCode(() -> new ExcursionRefCacheEvictionListener(providerOf(cacheManager))
                        .on(new ExcursionRefEvent.CategoryStateChanged(id)))
                .doesNotThrowAnyException();
    }

    private static void assertClears(ExcursionRefEvent event, String expectedCache) {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(expectedCache)).thenReturn(cache);

        new ExcursionRefCacheEvictionListener(providerOf(cacheManager)).on(event);

        verify(cache).clear();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<CacheManager> providerOf(CacheManager manager) {
        ObjectProvider<CacheManager> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(manager);
        return provider;
    }
}
