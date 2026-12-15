package com.example.demo.favorites.internal.application;

import com.example.demo.favorites.FavoriteRemap;
import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link FavoriteRemap} — the catalog calls this inside its slug-change transaction, so the hearts move
 * atomically with the slug. The bulk update bypasses the aggregate (no per-row {@code StateChanged} events),
 * so the whole liked-slugs cache is dropped instead: which users held the old slug is exactly what a bulk
 * statement does not know.
 */
@Component
class FavoriteSlugRemapHandler implements FavoriteRemap {

    private static final Logger log = LoggerFactory.getLogger(FavoriteSlugRemapHandler.class);

    private final FavoriteExcursionRepository favorites;

    FavoriteSlugRemapHandler(FavoriteExcursionRepository favorites) {
        this.favorites = favorites;
    }

    @Override
    @Transactional
    // The literal is FavoriteExcursionCache.LIKED_EXCURSIONS — package-private in the queries slice, so the
    // name is repeated here; the cache test pins the two together.
    @CacheEvict(cacheNames = "favorites.likedExcursions", allEntries = true)
    public int remapSlug(String oldSlug, String newSlug) {
        int moved = favorites.remapSlug(oldSlug, newSlug);
        if (moved > 0) {
            log.info("favorites: re-keyed {} like(s) from slug '{}' to '{}'", moved, oldSlug, newSlug);
        }
        return moved;
    }
}
