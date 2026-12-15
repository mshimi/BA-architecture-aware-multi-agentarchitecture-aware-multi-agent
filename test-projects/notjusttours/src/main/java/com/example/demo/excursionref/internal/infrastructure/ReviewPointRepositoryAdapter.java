package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.reviewpoint.ReviewPoint;
import com.example.demo.excursionref.internal.domain.reviewpoint.ReviewPointRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link ReviewPointRepository} over {@link ReviewPointJpaRepository}. */
@Repository
class ReviewPointRepositoryAdapter implements ReviewPointRepository {

    private final ReviewPointJpaRepository jpa;

    ReviewPointRepositoryAdapter(ReviewPointJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ReviewPoint save(ReviewPoint point) {
        return jpa.save(point);
    }

    @Override
    public Optional<ReviewPoint> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }

    @Override
    public List<ReviewPoint> findAll() {
        return jpa.findAll();
    }

    @Override
    public void saveAll(Collection<ReviewPoint> points) {
        jpa.saveAll(points);
    }

    @Override
    public int nextSortOrder() {
        return jpa.nextSortOrder();
    }
}
