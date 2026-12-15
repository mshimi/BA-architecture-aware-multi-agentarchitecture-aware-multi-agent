package com.example.demo.favorites.internal.infrastructure;

import com.example.demo.favorites.internal.domain.FavoriteExcursion;
import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link FavoriteExcursionRepository} over {@link FavoriteExcursionJpaRepository}. */
@Repository
class FavoriteExcursionRepositoryAdapter implements FavoriteExcursionRepository {

    private final FavoriteExcursionJpaRepository jpa;

    FavoriteExcursionRepositoryAdapter(FavoriteExcursionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public FavoriteExcursion save(FavoriteExcursion favorite) {
        return jpa.save(favorite);
    }

    @Override
    public void delete(FavoriteExcursion favorite) {
        jpa.delete(favorite);
    }

    @Override
    public Optional<FavoriteExcursion> findByUserAndExcursion(UUID userId, String excursionSlug) {
        return jpa.findByUserIdAndExcursionSlug(userId, excursionSlug);
    }

    @Override
    public List<FavoriteExcursion> findByUser(UUID userId) {
        return jpa.findByUserId(userId);
    }

    @Override
    public List<String> findSlugsByUser(UUID userId) {
        return jpa.findExcursionSlugsByUserId(userId);
    }

    @Override
    public int remapSlug(String oldSlug, String newSlug) {
        jpa.deleteCollidingWith(oldSlug, newSlug);
        return jpa.remapSlug(oldSlug, newSlug);
    }
}
