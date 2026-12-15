package com.example.demo.favorites.internal.application;

import com.example.demo.favorites.internal.domain.FavoriteExcursion;
import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import com.example.demo.favorites.internal.domain.LikerKind;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Like / unlike an excursion for a visitor. Symmetric and idempotent: liking an already-liked excursion is a
 * no-op, and unliking one that isn't liked is a no-op. A like inserts a {@link FavoriteExcursion} row; an unlike
 * deletes it — each publishing {@code FavoriteEvent.StateChanged} on save/delete. The favourite is keyed by the
 * excursion's storefront {@code slug}, so no excursion lookup is needed.
 */
@UseCase
public class FavoriteExcursionUseCase {

    private final FavoriteExcursionRepository favorites;

    FavoriteExcursionUseCase(FavoriteExcursionRepository favorites) {
        this.favorites = favorites;
    }

    /**
     * Mark {@code excursionSlug} as a favourite of {@code userId} (a {@code kind} visitor). No-op when already
     * liked — including when a concurrent request liked it first.
     *
     * <p>The lookup is the fast path; the {@code (user_id, excursion_id)} unique constraint is what actually holds.
     * A double-click, or a like racing the guest merge, used to pass the check twice and insert two rows — after
     * which the {@code Optional}-returning lookup threw {@code IncorrectResultSizeDataAccessException} and *every*
     * like and unlike of that pair 500ed permanently.
     *
     * <p>The loser of that race now gets a {@code DataIntegrityViolationException}, which is deliberately <em>not</em>
     * caught here: the violation surfaces when this transaction flushes, and Postgres has aborted it by then, so
     * swallowing it would only produce a rollback failure a moment later. The web layer maps it to the same success
     * the no-op path returns — the winner's row and event are the correct end state either way.
     */
    @Transactional
    public void like(UUID userId, LikerKind kind, String excursionSlug) {
        if (favorites.findByUserAndExcursion(userId, excursionSlug).isPresent()) {
            return; // already liked — idempotent
        }
        favorites.save(FavoriteExcursion.like(userId, kind, excursionSlug));
    }

    /** Remove {@code excursionSlug} from {@code userId}'s favourites. No-op when it is not liked. */
    @Transactional
    public void unlike(UUID userId, String excursionSlug) {
        favorites.findByUserAndExcursion(userId, excursionSlug).ifPresent(favorite -> {
            favorite.markUnliked();
            favorites.delete(favorite);
        });
    }
}
