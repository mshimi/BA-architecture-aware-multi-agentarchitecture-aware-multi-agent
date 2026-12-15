package com.example.demo.favorites;

/**
 * Maintenance port for the catalog's slug lifecycle: likes are keyed by the excursion's storefront slug (a
 * loose reference, no code coupling), and a slug is mutable — an admin re-deriving it from a new title used
 * to orphan every heart on the old slug (finding F3). The catalog's slug-change use case calls this in the
 * same transaction as the change, so the hearts move atomically with the slug.
 */
public interface FavoriteRemap {

    /**
     * Re-key every like from {@code oldSlug} to {@code newSlug}. A visitor who somehow holds likes on both
     * (the new slug was once another excursion's) keeps one; returns how many rows moved.
     */
    int remapSlug(String oldSlug, String newSlug);
}
