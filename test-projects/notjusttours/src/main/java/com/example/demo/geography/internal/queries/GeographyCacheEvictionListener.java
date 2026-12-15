package com.example.demo.geography.internal.queries;

import com.example.demo.geography.GeographyEvent;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Evicts the geography read-side caches when an aggregate changes. Runs synchronously right after the write
 * commits ({@link TransactionPhase#AFTER_COMMIT}) — tight local read-your-writes, and (unlike an
 * {@code @ApplicationModuleListener}) it adds no event-publication rows.
 *
 * <p>Because a {@code Detail} embeds its parent <em>names</em>, a change <strong>cascades</strong> to every
 * descendant cache that nests the changed aggregate: a country change clears country + city + area + location +
 * site; a city change clears city + area + location; an area change clears area + location. Writes are rare
 * admin edits, so the cascade cost is negligible. The {@link CacheManager} is resolved lazily via
 * {@link ObjectProvider}: a context without cache infrastructure (e.g. a sliced test) is a no-op.
 *
 * <p>Node-local only: this clears caches on the instance that handled the write; other instances converge within
 * the cache TTL (see {@code CacheConfig}).
 */
@Component
class GeographyCacheEvictionListener {

    private final ObjectProvider<CacheManager> cacheManager;

    GeographyCacheEvictionListener(ObjectProvider<CacheManager> cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(GeographyEvent event) {
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) {
            return; // no cache configured (e.g. a sliced test) — nothing to evict
        }
        for (String cacheName : cachesToEvict(event)) {
            Optional.ofNullable(manager.getCache(cacheName)).ifPresent(Cache::clear);
        }
    }

    /**
     * The changed aggregate's caches plus every descendant's whose {@code Detail} nests it — each type's
     * list cache together with its derived {@code id → Detail} index (Q5).
     */
    private static List<String> cachesToEvict(GeographyEvent event) {
        return switch (event) {
            case GeographyEvent.CountryStateChanged e -> List.of(
                    GeographyCaches.COUNTRIES, GeographyCaches.COUNTRIES_BY_ID,
                    GeographyCaches.CITIES, GeographyCaches.CITIES_BY_ID,
                    GeographyCaches.AREAS, GeographyCaches.AREAS_BY_ID,
                    GeographyCaches.LOCATIONS, GeographyCaches.LOCATIONS_BY_ID,
                    GeographyCaches.SITES, GeographyCaches.SITES_BY_ID,
                    GeographyCaches.PLACES_BOUNDS);
            case GeographyEvent.CityStateChanged e -> List.of(
                    GeographyCaches.CITIES, GeographyCaches.CITIES_BY_ID,
                    GeographyCaches.AREAS, GeographyCaches.AREAS_BY_ID,
                    GeographyCaches.LOCATIONS, GeographyCaches.LOCATIONS_BY_ID,
                    // a city polygon redraw moves the Google-autocomplete restriction rectangle
                    GeographyCaches.PLACES_BOUNDS);
            case GeographyEvent.AreaStateChanged e -> List.of(
                    GeographyCaches.AREAS, GeographyCaches.AREAS_BY_ID,
                    GeographyCaches.LOCATIONS, GeographyCaches.LOCATIONS_BY_ID);
            case GeographyEvent.LocationStateChanged e -> List.of(
                    GeographyCaches.LOCATIONS, GeographyCaches.LOCATIONS_BY_ID);
            case GeographyEvent.SiteStateChanged e -> List.of(
                    GeographyCaches.SITES, GeographyCaches.SITES_BY_ID);
        };
    }
}
