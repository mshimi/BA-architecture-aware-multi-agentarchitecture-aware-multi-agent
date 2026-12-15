package com.example.demo.geography.internal.queries;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.geography.GeographyEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * Unit test for the geography read-side cache eviction: each event clears exactly its hierarchy cascade
 * (self + descendant caches whose Detail nests it) and nothing else, and a context without cache infrastructure
 * is tolerated. Pure Mockito, no Spring context (the integration suite runs with {@code spring.cache.type=none}).
 */
class GeographyCacheEvictionListenerTest {

    private static final List<String> ALL = List.of(
            GeographyCaches.COUNTRIES, GeographyCaches.CITIES, GeographyCaches.AREAS,
            GeographyCaches.LOCATIONS, GeographyCaches.SITES);

    private final UUID id = UUID.randomUUID();

    @Test
    void countryChangeCascadesToAllDescendants() {
        assertEvicts(new GeographyEvent.CountryStateChanged(id),
                GeographyCaches.COUNTRIES, GeographyCaches.CITIES, GeographyCaches.AREAS,
                GeographyCaches.LOCATIONS, GeographyCaches.SITES);
    }

    @Test
    void cityChangeCascadesToAreasAndLocations() {
        assertEvicts(new GeographyEvent.CityStateChanged(id),
                GeographyCaches.CITIES, GeographyCaches.AREAS, GeographyCaches.LOCATIONS);
    }

    @Test
    void areaChangeCascadesToLocations() {
        assertEvicts(new GeographyEvent.AreaStateChanged(id), GeographyCaches.AREAS, GeographyCaches.LOCATIONS);
    }

    @Test
    void locationChangeEvictsOnlyLocations() {
        assertEvicts(new GeographyEvent.LocationStateChanged(id), GeographyCaches.LOCATIONS);
    }

    @Test
    void siteChangeEvictsOnlySites() {
        assertEvicts(new GeographyEvent.SiteStateChanged(id), GeographyCaches.SITES);
    }

    @Test
    void toleratesNoCacheManager() {
        Assertions.assertThatCode(() -> new GeographyCacheEvictionListener(providerOf(null))
                        .on(new GeographyEvent.CountryStateChanged(id)))
                .doesNotThrowAnyException();
    }

    private void assertEvicts(GeographyEvent event, String... expected) {
        CacheManager cacheManager = mock(CacheManager.class);
        Map<String, Cache> caches = new HashMap<>();
        for (String name : ALL) {
            Cache cache = mock(Cache.class);
            caches.put(name, cache);
            when(cacheManager.getCache(name)).thenReturn(cache);
        }
        Set<String> expectedSet = Set.of(expected);

        new GeographyCacheEvictionListener(providerOf(cacheManager)).on(event);

        for (String name : ALL) {
            if (expectedSet.contains(name)) {
                verify(caches.get(name)).clear();
            } else {
                verify(caches.get(name), never()).clear();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<CacheManager> providerOf(CacheManager manager) {
        ObjectProvider<CacheManager> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(manager);
        return provider;
    }
}
