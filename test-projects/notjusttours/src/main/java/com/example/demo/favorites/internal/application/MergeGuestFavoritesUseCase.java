package com.example.demo.favorites.internal.application;

import com.example.demo.favorites.internal.domain.FavoriteExcursion;
import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import com.example.demo.favorites.internal.domain.LikerKind;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hands a guest's liked excursions over to a customer account at sign-in / registration — the favourites
 * counterpart to the cart merge: a visitor likes excursions as a guest, signs in, and their likes follow them.
 * Reacts (via {@code FavoriteMergeListener}) to the {@code security} module's {@code GuestAuthenticated} event.
 *
 * <p>Each guest like is re-owned to the customer, skipping any excursion the customer has already liked (its
 * {@code (user_id, excursion_id)} row would otherwise collide) — the skipped guest row is simply left behind
 * with the abandoned guest id. Idempotent: once the guest has no likes (a redelivered event, or the merge
 * already ran) it is a no-op.
 */
@UseCase
public class MergeGuestFavoritesUseCase {

    private final FavoriteExcursionRepository favorites;

    MergeGuestFavoritesUseCase(FavoriteExcursionRepository favorites) {
        this.favorites = favorites;
    }

    @Transactional
    public void execute(Command command) {
        List<FavoriteExcursion> guestLikes = favorites.findByUser(command.guestId());
        if (guestLikes.isEmpty()) {
            return;
        }
        for (FavoriteExcursion like : guestLikes) {
            boolean alreadyLiked = favorites
                    .findByUserAndExcursion(command.userId(), like.excursionId())
                    .isPresent();
            if (alreadyLiked) {
                continue; // the account already likes this excursion — skip (leave the guest row behind)
            }
            like.reassignTo(command.userId(), LikerKind.CUSTOMER);
            favorites.save(like); // publishes the like's registered FavoriteEvent.StateChanged events
        }
    }

    /** Merge the likes of {@code guestId} into the account {@code userId}. */
    public record Command(UUID guestId, UUID userId) {
    }
}
