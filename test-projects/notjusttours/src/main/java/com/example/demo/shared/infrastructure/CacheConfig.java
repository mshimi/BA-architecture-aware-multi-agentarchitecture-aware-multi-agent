package com.example.demo.shared.infrastructure;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * Enables Spring's cache abstraction app-wide. The cache manager itself is Boot-auto-configured from
 * {@code spring.cache.*} (Caffeine in production — see {@code spring.cache.caffeine.spec} in
 * {@code application.properties}; a {@code NoOpCacheManager} under {@code spring.cache.type=none} in tests), so
 * the provider and its spec (bounded size + a time-based backstop, with stats for {@code /actuator/caches}) stay
 * external config rather than a hard-wired bean.
 *
 * <p>Reference-data caches (e.g. {@code excursionref}) are invalidated on write by domain-event listeners, so the
 * local node is fresh immediately; the TTL only bounds staleness on <em>other</em> instances, because in-process
 * eviction is node-local. For instant cross-node invalidation, move to a shared cache (Redis) or
 * Modulith-externalized eviction — at which point the cached view records must be made serializable.
 */
@Configuration
@EnableCaching
public class CacheConfig {
}
