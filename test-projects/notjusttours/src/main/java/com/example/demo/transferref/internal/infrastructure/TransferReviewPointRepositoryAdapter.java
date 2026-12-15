package com.example.demo.transferref.internal.infrastructure;

import com.example.demo.transferref.internal.domain.transferreviewpoint.TransferReviewPoint;
import com.example.demo.transferref.internal.domain.transferreviewpoint.TransferReviewPointRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link TransferReviewPointRepository} over
 * {@link TransferReviewPointJpaRepository}.
 */
@Repository
class TransferReviewPointRepositoryAdapter implements TransferReviewPointRepository {

    private final TransferReviewPointJpaRepository jpa;

    TransferReviewPointRepositoryAdapter(TransferReviewPointJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TransferReviewPoint save(TransferReviewPoint point) {
        return jpa.save(point);
    }

    @Override
    public Optional<TransferReviewPoint> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }
}
