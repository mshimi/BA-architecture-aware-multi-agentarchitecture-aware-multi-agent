package com.example.demo.catalog;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

/**
 * Small read port for the review module: what catalog knows about an excursion that a review needs at
 * registration time — the assigned review-point ids (definitions live in {@code excursionref}), the
 * excursion's identity (slug, supplier) and the LIVE storefront row's id, if the excursion is currently on
 * sale. Same shape of seam as {@code iam.UserDirectory}. An implementation lives under
 * {@code internal/queries}.
 */
public interface ExcursionReviewFacts {

    /** Empty when the excursion id is unknown. */
    Optional<Facts> forExcursion(UUID excursionId);

    /**
     * {@code reviewPointIds} are the assigned points in the excursion's EFFECTIVE display order — its own
     * arrangement if it has one, else the reference lists' global order — which is the order a review form asks
     * them in. {@code liveExcursionId} is null when the excursion has no LIVE row right now (off sale).
     * {@code slug} and {@code supplierId} are the excursion's own — both non-null in catalog's schema.
     */
    record Facts(List<UUID> reviewPointIds, UUID liveExcursionId, String slug, UUID supplierId) {
    }
}
