package com.example.demo.currency.internal.queries;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import org.springframework.boot.cache.autoconfigure.CacheManagerCustomizer;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Gives {@link CurrencyCaches#DETAILS} its own short-TTL Caffeine cache instead of the app-wide
 * 30-minute spec. FX rates price real charges (the strict converter reads this cache on the payment
 * path), and the app-wide TTL leaves two staleness windows the event eviction cannot close: eviction
 * is node-local (another instance keeps serving old rates until its TTL), and a cache miss that reads
 * just before an admin write commits can re-insert the pre-commit list right after the after-commit
 * clear. A one-minute backstop over a four-row query closes both cheaply; the synchronous event
 * eviction remains the fast path on the writing node.
 *
 * <p>Applied only when the auto-configured manager is Caffeine — under {@code spring.cache.type=none}
 * (tests) the customizer never runs.
 */
@Configuration
class CurrencyCacheConfig {

    @Bean
    CacheManagerCustomizer<CaffeineCacheManager> currencyDetailsCacheCustomizer() {
        return manager -> manager.registerCustomCache(CurrencyCaches.DETAILS,
                Caffeine.newBuilder()
                        .maximumSize(1)
                        .expireAfterWrite(Duration.ofMinutes(1))
                        .recordStats()
                        .build());
    }
}
