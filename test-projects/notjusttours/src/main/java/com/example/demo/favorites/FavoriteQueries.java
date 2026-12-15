package com.example.demo.favorites;

import java.util.List;
import java.util.UUID;

/**
 * Read API for the {@code favorites} module: the excursions a visitor has liked (so storefront cards can show
 * the heart as filled). An implementation lives under {@code internal/queries}.
 */
public interface FavoriteQueries {

    /**
     * The storefront slugs of every excursion this visitor has liked, most-recently-liked first (empty if none).
     * Cached per visitor and evicted whenever they like or unlike an excursion.
     */
    List<String> likedExcursionSlugs(UUID userId);
}
