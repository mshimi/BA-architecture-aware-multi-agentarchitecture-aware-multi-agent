package com.example.demo.review.internal.queries;

import com.example.demo.catalog.ExcursionRatingSource;
import com.example.demo.review.internal.domain.Review;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The review module's answer to catalog's {@link ExcursionRatingSource} SPI — the real review aggregate the
 * live projection materialises onto the storefront card. Follows the stats rule: every genuine SUBMITTED
 * review counts (admin-seeded rows are excluded, the same provenance filter as the public stats endpoint);
 * consent and text moderation gate display of a review, never its numbers.
 */
@Component("reviewExcursionRatingSource")
class ExcursionRatingSourceHandler implements ExcursionRatingSource {

    private final ReviewReadRepository repository;

    ExcursionRatingSourceHandler(ReviewReadRepository repository) {
        this.repository = repository;
    }

    @Override
    public Rating ratingFor(UUID excursionId) {
        long count = repository.countSubmittedForExcursion(Review.Status.SUBMITTED, excursionId);
        Double average = repository.averageOverallForExcursion(Review.Status.SUBMITTED, excursionId);
        return new Rating((int) count,
                average == null ? null : BigDecimal.valueOf(average).setScale(2, RoundingMode.HALF_UP));
    }
}
