package com.example.demo.review.internal.web.storefront;

import com.example.demo.review.ReviewQueries;
import com.example.demo.review.ReviewedService;
import java.time.Instant;
import java.util.UUID;

/**
 * A published review as the storefront sees it — the public projection of
 * {@link ReviewQueries.PublishedReview} <strong>without the owner id</strong>: a public surface has no
 * business exposing account ids (the display-name question is the frontend hand-off's).
 */
public record StorefrontReviewView(UUID id, ReviewedService serviceKind, UUID serviceId, int overallRating,
        String comment, int platformRating, String websiteComment, Instant submittedAt) {

    static StorefrontReviewView from(ReviewQueries.PublishedReview review) {
        return new StorefrontReviewView(review.id(), review.serviceKind(), review.serviceId(),
                review.overallRating(), review.comment(), review.platformRating(), review.websiteComment(),
                review.submittedAt());
    }
}
