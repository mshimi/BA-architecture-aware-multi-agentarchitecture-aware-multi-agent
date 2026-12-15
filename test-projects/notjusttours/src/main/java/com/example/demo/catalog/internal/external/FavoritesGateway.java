package com.example.demo.catalog.internal.external;

import com.example.demo.favorites.FavoriteQueries;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code favorites} module — the single place the catalog storefront reads which
 * excursions a visitor has liked (so a card shows the heart filled). Wraps {@link FavoriteQueries} and returns a
 * plain {@link Set} of storefront slugs (no foreign type crosses the boundary).
 */
@Component("catalogFavoritesGateway")
public class FavoritesGateway {

    private final FavoriteQueries favorites;

    FavoritesGateway(FavoriteQueries favorites) {
        this.favorites = favorites;
    }

    /** The storefront slugs of every excursion this visitor has liked, as a {@link Set} for O(1) membership (empty if none). */
    public Set<String> likedExcursionSlugs(UUID userId) {
        return Set.copyOf(favorites.likedExcursionSlugs(userId));
    }

    /**
     * The same slugs, <strong>most-recently-liked first</strong> — the order the module returns them in.
     *
     * <p>Both shapes exist because they answer different questions. The {@link #likedExcursionSlugs(UUID) set} is
     * for flagging hearts while mapping a page of cards, where only membership matters and order would be a
     * pointless copy. This list is for the wishlist, where the order <em>is</em> the content: it is the only
     * record of when somebody liked something, so passing it through a {@code Set} would silently lose the one
     * thing that decides what the visitor sees first.
     */
    public List<String> likedExcursionSlugsInOrder(UUID userId) {
        return favorites.likedExcursionSlugs(userId);
    }
}
