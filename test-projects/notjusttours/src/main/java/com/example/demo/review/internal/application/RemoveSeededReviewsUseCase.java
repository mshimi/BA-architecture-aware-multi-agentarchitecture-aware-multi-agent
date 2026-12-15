package com.example.demo.review.internal.application;

import com.example.demo.catalog.ExcursionRatingSource;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sweeps admin-seeded reviews back out — for one excursion, or every seeded row across all excursions. Only
 * rows carrying the {@code adminSeeded} marker go; a customer's review can never be touched from here, no
 * matter what ids arrive. Answers how many went, because "removed 0" and "removed 200" are different facts
 * the admin page must show.
 *
 * <p>Every touched excursion gets an {@code ExcursionRatingSource.Changed} (catalog's own contract) after
 * commit, so its live storefront card drops the swept figures — a wholesale sweep collects the affected ids
 * <em>before</em> the bulk delete, because afterwards nobody remembers who was seeded.
 */
@UseCase
public class RemoveSeededReviewsUseCase {

    private final ReviewRepository reviews;
    private final ApplicationEventPublisher events;
    private final com.example.demo.review.internal.queries.HomepageTestimonials testimonials;

    RemoveSeededReviewsUseCase(ReviewRepository reviews, ApplicationEventPublisher events,
            com.example.demo.review.internal.queries.HomepageTestimonials testimonials) {
        this.reviews = reviews;
        this.events = events;
        this.testimonials = testimonials;
    }

    @Transactional
    public int removeForExcursion(UUID excursionId) {
        int removed = reviews.deleteSeededForExcursion(excursionId);
        if (removed > 0) {
            events.publishEvent(new ExcursionRatingSource.Changed(excursionId));
            testimonials.evict();   // swept rows may be on the homepage snapshot right now
        }
        return removed;
    }

    @Transactional
    public int removeAll() {
        List<UUID> touched = reviews.seededExcursionIds();
        int removed = reviews.deleteAllSeeded();
        touched.forEach(excursionId -> events.publishEvent(new ExcursionRatingSource.Changed(excursionId)));
        if (removed > 0) {
            testimonials.evict();   // swept rows may be on the homepage snapshot right now
        }
        return removed;
    }
}
