package com.example.demo.favorites.internal.infrastructure;

import com.example.demo.favorites.internal.domain.FavoriteExcursion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link FavoriteExcursion}. Package-private — reached only through
 * {@link FavoriteExcursionRepositoryAdapter}. Save/delete publish the aggregate's registered
 * {@code FavoriteEvent.StateChanged} events.
 */
interface FavoriteExcursionJpaRepository extends JpaRepository<FavoriteExcursion, UUID> {

    Optional<FavoriteExcursion> findByUserIdAndExcursionSlug(UUID userId, String excursionSlug);

    List<FavoriteExcursion> findByUserId(UUID userId);

    /** Slug-only projection of a user's likes, newest first — avoids loading whole entities for the like-list read. */
    @Query("select f.excursionSlug from FavoriteExcursion f where f.userId = :userId order by f.likedAt desc")
    List<String> findExcursionSlugsByUserId(@Param("userId") UUID userId);

    /**
     * Drop old-slug likes whose owner already holds a like on the new slug — running before
     * {@link #remapSlug} keeps the bulk update clear of the {@code (user_id, excursion_id)} unique constraint.
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query("delete from FavoriteExcursion f where f.excursionSlug = :oldSlug and exists "
            + "(select 1 from FavoriteExcursion g where g.userId = f.userId and g.excursionSlug = :newSlug)")
    int deleteCollidingWith(@Param("oldSlug") String oldSlug, @Param("newSlug") String newSlug);

    @org.springframework.data.jpa.repository.Modifying
    @Query("update FavoriteExcursion f set f.excursionSlug = :newSlug where f.excursionSlug = :oldSlug")
    int remapSlug(@Param("oldSlug") String oldSlug, @Param("newSlug") String newSlug);
}
