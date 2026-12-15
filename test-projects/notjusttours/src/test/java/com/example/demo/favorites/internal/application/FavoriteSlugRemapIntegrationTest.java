package com.example.demo.favorites.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.favorites.FavoriteRemap;
import com.example.demo.favorites.internal.domain.FavoriteExcursion;
import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import com.example.demo.favorites.internal.domain.LikerKind;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link FavoriteRemap#remapSlug}: a catalog slug change moves every heart to the new slug (finding F3 —
 * slug-keyed likes were orphaned by a re-derived slug), and a visitor already holding a like on the new slug
 * keeps exactly one (the collision rows go first, keeping the unique constraint clear).
 */
@SpringBootTest
class FavoriteSlugRemapIntegrationTest {

    @Autowired
    FavoriteExcursionRepository favorites;

    @Autowired
    FavoriteRemap remap;

    @Test
    @Transactional
    void movesHeartsToTheNewSlug() {
        UUID visitor = UUID.randomUUID();
        favorites.save(FavoriteExcursion.like(visitor, LikerKind.GUEST, "old-slug"));

        int moved = remap.remapSlug("old-slug", "new-slug");

        assertThat(moved).isEqualTo(1);
        assertThat(favorites.findSlugsByUser(visitor)).containsExactly("new-slug");
    }

    @Test
    @Transactional
    void aVisitorHoldingBothSlugsKeepsExactlyOne() {
        UUID visitor = UUID.randomUUID();
        favorites.save(FavoriteExcursion.like(visitor, LikerKind.CUSTOMER, "old-slug"));
        favorites.save(FavoriteExcursion.like(visitor, LikerKind.CUSTOMER, "new-slug"));

        remap.remapSlug("old-slug", "new-slug");

        assertThat(favorites.findSlugsByUser(visitor)).containsExactly("new-slug");
    }

    @Test
    @Transactional
    void otherSlugsAreUntouched() {
        UUID visitor = UUID.randomUUID();
        favorites.save(FavoriteExcursion.like(visitor, LikerKind.GUEST, "unrelated"));

        assertThat(remap.remapSlug("old-slug", "new-slug")).isZero();
        assertThat(favorites.findSlugsByUser(visitor)).containsExactly("unrelated");
    }
}
