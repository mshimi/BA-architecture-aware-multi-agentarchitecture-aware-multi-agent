package com.example.demo.review.internal.application;

import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.queries.HomepageTestimonials;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin's publication toggle. Publishing is <strong>consent-gated in the domain</strong>: a review
 * whose customer did not opt in at submit is refused with an {@code IllegalStateException} — no surface can
 * expose a non-consented review. Hiding is always allowed. Whether the review actually shows also depends
 * on the text-moderation state ({@code Review.isPubliclyVisible()} folds all gates).
 *
 * <p>Either way the homepage testimonials snapshot is evicted: publication is exactly the act that changes
 * what that snapshot may show, and a HIDDEN review lingering on the homepage for up to a day would make the
 * admin's takedown a lie. (The frontend's own 24h fetch cache still applies — accepted by requirement.)
 */
@UseCase
public class SetReviewPublicationUseCase {

    private final ReviewRepository reviews;
    private final HomepageTestimonials testimonials;

    SetReviewPublicationUseCase(ReviewRepository reviews, HomepageTestimonials testimonials) {
        this.reviews = reviews;
        this.testimonials = testimonials;
    }

    /** Show or take down; {@code adminId} is the acting admin (audit trail on the use-case log). */
    public sealed interface Command permits Publish, Hide {
        UUID reviewId();
    }

    /** Show the (consented) review publicly. */
    public record Publish(UUID reviewId, UUID adminId) implements Command {
    }

    /** Take the review off the public surface. */
    public record Hide(UUID reviewId, UUID adminId) implements Command {
    }

    @Transactional
    public void execute(Command command) {
        Review review = reviews.findById(command.reviewId())
                .orElseThrow(() -> new ReviewException.ReviewNotFound(command.reviewId()));
        switch (command) {
            case Publish publish -> review.publish();
            case Hide hide -> review.hide();
        }
        reviews.save(review);
        testimonials.evict();
    }
}
