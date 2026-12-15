package com.example.demo.review.internal.application;

import com.example.demo.catalog.ExcursionRatingSource;
import com.example.demo.review.ReviewException;
import com.example.demo.review.ReviewedService;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.external.FulfilmentGateway;
import com.example.demo.shared.annotations.UseCase;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * The customer fills in and sends their waiting review — once. Ownership is checked <em>here</em>, not at
 * the controller: a review that exists but belongs to someone else is indistinguishable from an unknown one
 * (no existence leak). All content rules (1–5 ranges, frozen-point matching, once-only, moderation
 * derivation, the consent default) live on the {@link Review} aggregate.
 *
 * <p>An excursion submit also stamps the overall rating back onto the fulfilment trip — synchronous and in
 * the same transaction, so either the review is SUBMITTED <em>and</em> the trip stamped, or neither — and
 * announces {@code ExcursionRatingSource.Changed} (catalog's own contract), so the live storefront card
 * recomputes its rating figures after commit. Fulfilment's side is lenient (unknown reference no-ops) and
 * idempotent (first stamp wins), so the call cannot fail a legitimate submit.
 */
@UseCase
public class SubmitReviewUseCase {

    private final ReviewRepository reviews;
    private final FulfilmentGateway fulfilment;
    private final ApplicationEventPublisher events;

    SubmitReviewUseCase(ReviewRepository reviews, FulfilmentGateway fulfilment, ApplicationEventPublisher events) {
        this.reviews = reviews;
        this.fulfilment = fulfilment;
        this.events = events;
    }

    /**
     * The customer's answers. {@code pointRatings} may skip frozen points but not invent any;
     * {@code consentToPublish} is their explicit homepage choice (the UI defaults it to {@code false});
     * {@code showName} is the separate, narrower choice to have their first name shown beside the quote.
     */
    public record Command(UUID reviewId, UUID ownerId, Map<UUID, Integer> pointRatings, int overallRating,
            String comment, int platformRating, String websiteComment, boolean consentToPublish,
            boolean showName) {
    }

    @Transactional
    public void execute(Command command) {
        Review review = reviews.findById(command.reviewId())
                .filter(found -> found.ownerId().equals(command.ownerId()))
                .orElseThrow(() -> new ReviewException.ReviewNotFound(command.reviewId()));
        review.submit(command.pointRatings(), command.overallRating(), command.comment(),
                command.platformRating(), command.websiteComment(), command.consentToPublish(),
                command.showName());
        reviews.save(review);
        if (review.serviceKind() == ReviewedService.EXCURSION) {
            fulfilment.recordExcursionReviewed(review.bookingReference(), command.overallRating());
            events.publishEvent(new ExcursionRatingSource.Changed(((ExcursionReview) review).excursionId()));
        }
    }
}
