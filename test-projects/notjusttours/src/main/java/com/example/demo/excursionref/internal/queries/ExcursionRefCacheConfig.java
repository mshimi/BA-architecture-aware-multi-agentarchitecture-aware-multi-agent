package com.example.demo.excursionref.internal.queries;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.cache.autoconfigure.CacheManagerCustomizer;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Gives the five excursionref list caches their own short-TTL Caffeine spec instead of the app-wide
 * 30-minute one (Q2, mirroring the currency module's config). The event eviction cannot close two
 * staleness windows on its own: it is node-local (another instance keeps serving the old list until its
 * TTL), and a cache miss that reads the DB just before an admin write commits can re-insert the pre-commit
 * list right <em>after</em> the after-commit {@code clear()} — pinning stale reference data (including the
 * catalog's publish-validation {@code active()} re-checks) for the full TTL. A one-minute backstop over
 * five small single-entry list caches closes both cheaply; the synchronous event eviction remains the fast
 * path on the writing node.
 *
 * <p>Applied only when the auto-configured manager is Caffeine — under {@code spring.cache.type=none}
 * (tests) the customizer never runs.
 */
@Configuration
class ExcursionRefCacheConfig {

    private static final List<String> CACHES = List.of(
            ExcursionRefCaches.CATEGORIES, ExcursionRefCaches.TAGS, ExcursionRefCaches.INFO_ITEMS,
            ExcursionRefCaches.REVIEW_POINTS, ExcursionRefCaches.BOOKING_FIELDS);

    @Bean
    CacheManagerCustomizer<CaffeineCacheManager> excursionRefCacheCustomizer() {
        return manager -> CACHES.forEach(name -> manager.registerCustomCache(name,
                Caffeine.newBuilder()
                        .maximumSize(1)
                        .expireAfterWrite(Duration.ofMinutes(1))
                        .recordStats()
                        .build()));
    }
}
