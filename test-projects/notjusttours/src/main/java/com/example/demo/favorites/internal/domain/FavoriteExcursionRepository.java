package com.example.demo.favorites.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link FavoriteExcursion} aggregate. Implemented by an adapter under
 * {@code internal/infrastructure} over Spring Data JPA.
 */
public interface FavoriteExcursionRepository {

    FavoriteExcursion save(FavoriteExcursion favorite);

    void delete(FavoriteExcursion favorite);

    Optional<FavoriteExcursion> findByUserAndExcursion(UUID userId, String excursionSlug);

    List<FavoriteExcursion> findByUser(UUID userId);

    /** The storefront slugs of every excursion {@code userId} has liked, most-recently-liked first. */
    List<String> findSlugsByUser(UUID userId);

    /**
     * Re-key every like from {@code oldSlug} to {@code newSlug} (catalog slug change); likes whose owner
     * already holds the new slug are dropped first so the unique constraint stays clear. Returns rows moved.
     */
    int remapSlug(String oldSlug, String newSlug);
}
