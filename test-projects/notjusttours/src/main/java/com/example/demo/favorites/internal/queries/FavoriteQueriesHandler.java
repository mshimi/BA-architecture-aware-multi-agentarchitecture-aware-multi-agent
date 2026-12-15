package com.example.demo.favorites.internal.queries;

import com.example.demo.favorites.FavoriteQueries;
import com.example.demo.shared.annotations.Queries;
import java.util.List;
import java.util.UUID;

/**
 * Read-side handler implementing {@link FavoriteQueries}: delegates the liked-excursion read to the cached
 * {@link FavoriteExcursionCache} (one cached slug-list per visitor).
 */
@Queries
class FavoriteQueriesHandler implements FavoriteQueries {

    private final FavoriteExcursionCache favorites;

    FavoriteQueriesHandler(FavoriteExcursionCache favorites) {
        this.favorites = favorites;
    }

    @Override
    public List<String> likedExcursionSlugs(UUID userId) {
        return favorites.likedSlugs(userId);
    }
}
