package com.example.demo.transferref.internal.domain.transferreviewpoint;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for the {@link TransferReviewPoint} aggregate — the domain's own contract, implemented by
 * an adapter under {@code internal/infrastructure}. {@link #existsBySlug(String)} backs the uniqueness check
 * the handler runs before registering (the database's unique constraint is the real guard).
 */
public interface TransferReviewPointRepository {

    TransferReviewPoint save(TransferReviewPoint point);

    Optional<TransferReviewPoint> findById(UUID id);

    boolean existsBySlug(String slug);
}
