package com.example.demo.review.internal.web.customer;

import com.example.demo.review.ReviewQueries;
import com.example.demo.review.ReviewedService;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The customer's own view of one review — everything the form needs for an open one (the frozen points with
 * their labels, ready to render), and the full answers for a sent one.
 */
public record CustomerReviewView(UUID id, String bookingReference, int legIndex, ReviewedService serviceKind,
        UUID serviceId, boolean submitted, Set<UUID> reviewPointIds, List<PointView> points,
        Map<UUID, Integer> pointRatings, Integer overallRating, String comment, Integer platformRating,
        String websiteComment, boolean consentToPublish, boolean showName, Instant createdAt,
        Instant submittedAt) {

    /** One frozen point: the id keys the rating, label and icon render the row. */
    public record PointView(UUID pointId, String slug, Translated<String> label, String iconKey) {
    }

    static CustomerReviewView from(ReviewQueries.MyReview review) {
        return new CustomerReviewView(review.id(), review.bookingReference(), review.legIndex(),
                review.serviceKind(), review.serviceId(), review.submitted(), review.reviewPointIds(),
                review.points().stream()
                        .map(p -> new PointView(p.pointId(), p.slug(), p.label(), p.iconKey()))
                        .toList(),
                review.pointRatings(), review.overallRating(), review.comment(), review.platformRating(),
                review.websiteComment(), review.consentToPublish(), review.showName(), review.createdAt(),
                review.submittedAt());
    }

    /** Straight off the aggregate — the get-or-open endpoint returns what was just loaded or minted. */
    static CustomerReviewView from(Review review) {
        return new CustomerReviewView(review.id(), review.bookingReference(), review.legIndex(),
                review.serviceKind(), review.serviceId(), review.status() == Review.Status.SUBMITTED,
                review.reviewPointIds(),
                review.reviewPoints().stream()
                        .map(p -> new PointView(p.pointId(), p.slug(), p.label(), p.iconKey()))
                        .toList(),
                review.pointRatings(), review.overallRating(), review.comment(), review.platformRating(),
                review.websiteComment(), review.consentToPublish(), review.showName(), review.createdAt(),
                review.submittedAt());
    }
}
