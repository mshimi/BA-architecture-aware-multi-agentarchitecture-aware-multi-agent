package com.example.demo.favorites.internal.queries;

import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * The cache boundary for a visitor's liked-excursion slugs. One entry per user (keyed by user id), holding that
 * user's full slug list — so marking hearts across the storefront is a single cached read instead of a query per
 * page. {@link FavoriteExcursionCacheEvictionListener} evicts a user's entry the moment they like or unlike an
 * excursion, so the cache is refreshed on the very next read.
 *
 * <p>A separate bean from {@link FavoriteQueriesHandler} on purpose: the {@code @Cacheable} call must cross a
 * proxy boundary, and a handler calling its own cacheable method would bypass the cache aspect via
 * self-invocation. The returned list is immutable ({@code List.copyOf}) — it is a shared cache value.
 */
@Component
class FavoriteExcursionCache {

    /** Cache of each visitor's liked-excursion slugs, keyed by user id. Evicted per user on like / unlike. */
    static final String LIKED_EXCURSIONS = "favorites.likedExcursions";

    private final FavoriteExcursionRepository favorites;

    FavoriteExcursionCache(FavoriteExcursionRepository favorites) {
        this.favorites = favorites;
    }

    @Cacheable(cacheNames = LIKED_EXCURSIONS, key = "#userId")
    List<String> likedSlugs(UUID userId) {
        return List.copyOf(favorites.findSlugsByUser(userId));
    }
}
