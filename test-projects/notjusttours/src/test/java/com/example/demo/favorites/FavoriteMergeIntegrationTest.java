package com.example.demo.favorites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.favorites.internal.application.FavoriteExcursionUseCase;
import com.example.demo.favorites.internal.application.MergeGuestFavoritesUseCase;
import com.example.demo.favorites.internal.domain.FavoriteExcursion;
import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import com.example.demo.favorites.internal.domain.LikerKind;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Full-context test of the guest → account favourites merge against a real database: a guest likes two
 * excursions, one of which the account already likes; the merge moves the fresh one over and leaves the
 * duplicate behind (no unique-constraint violation). Transactional (rolls back).
 */
@SpringBootTest
@Transactional
class FavoriteMergeIntegrationTest {

    @Autowired
    FavoriteExcursionUseCase favorites;

    @Autowired
    MergeGuestFavoritesUseCase merge;

    @Autowired
    FavoriteQueries queries;

    @Autowired
    FavoriteExcursionRepository repository;

    @Autowired
    EntityManager em;

    @Test
    void movesGuestLikesToTheAccountAndSkipsDuplicates() {
        UUID guestId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        favorites.like(guestId, LikerKind.GUEST, "excursion-a");
        favorites.like(guestId, LikerKind.GUEST, "excursion-b");
        favorites.like(userId, LikerKind.CUSTOMER, "excursion-a"); // the account already likes A

        merge.execute(new MergeGuestFavoritesUseCase.Command(guestId, userId));

        // A was already the account's; B moved over.
        assertThat(queries.likedExcursionSlugs(userId)).containsExactlyInAnyOrder("excursion-a", "excursion-b");
        // The guest's duplicate A is left behind; B is gone (re-owned).
        assertThat(queries.likedExcursionSlugs(guestId)).containsExactly("excursion-a");
    }

    @Test
    void theUserExcursionPairIsUniqueInTheDatabase() {
        // F1: the entity Javadoc, the package-info and this class's own Javadoc all claimed this pair was unique;
        // the table only had a non-unique index. Inserting the duplicate the check-then-act guard would have let
        // through under a race must now be rejected by the database itself.
        UUID userId = UUID.randomUUID();
        favorites.like(userId, LikerKind.CUSTOMER, "excursion-dup");
        FavoriteExcursion duplicate = FavoriteExcursion.like(userId, LikerKind.CUSTOMER, "excursion-dup");

        // Bypassing the use case is the point: it is the constraint under test, not the guard in front of it.
        // Asserted by name rather than by exception type — a direct flush surfaces Hibernate's own
        // ConstraintViolationException, while the same violation reaching commit through the transaction manager is
        // translated to Spring's DataIntegrityViolationException. What matters is which constraint refused it.
        assertThatThrownBy(() -> {
            repository.save(duplicate);
            em.flush();
        }).hasMessageContaining("uq_customer_favorites_user_excursion");
    }

    @Test
    void likingTwiceThroughTheUseCaseStaysASilentNoOp() {
        UUID userId = UUID.randomUUID();

        favorites.like(userId, LikerKind.CUSTOMER, "excursion-twice");
        favorites.like(userId, LikerKind.CUSTOMER, "excursion-twice");

        assertThat(queries.likedExcursionSlugs(userId)).containsExactly("excursion-twice");
    }
}
