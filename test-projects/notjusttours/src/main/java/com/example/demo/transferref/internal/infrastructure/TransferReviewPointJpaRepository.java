package com.example.demo.transferref.internal.infrastructure;

import com.example.demo.transferref.internal.domain.transferreviewpoint.TransferReviewPoint;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository behind {@link TransferReviewPointRepositoryAdapter}. */
interface TransferReviewPointJpaRepository extends JpaRepository<TransferReviewPoint, UUID> {

    boolean existsBySlug(String slug);
}
