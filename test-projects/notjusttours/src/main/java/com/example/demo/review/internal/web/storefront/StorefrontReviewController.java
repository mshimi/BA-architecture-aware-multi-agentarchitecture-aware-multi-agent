package com.example.demo.review.internal.web.storefront;

import com.example.demo.review.ReviewQueries;
import com.example.demo.review.internal.queries.HomepageTestimonials;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The open storefront surface ({@code /api/public/reviews}, no authentication, GET only): the homepage's
 * published reviews and the rating aggregates. Only fully gated reviews appear (customer consent + admin
 * published + text cleared); the stats aggregate every submitted review regardless. Reads only — nothing
 * here can throw a domain failure, so no error mapping is needed beyond the app-wide advice.
 */
@RestController
@RequestMapping("/api/public/reviews")
class StorefrontReviewController {

    private final ReviewQueries queries;
    private final HomepageTestimonials testimonials;

    StorefrontReviewController(ReviewQueries queries, HomepageTestimonials testimonials) {
        this.queries = queries;
        this.testimonials = testimonials;
    }

    /**
     * The homepage's testimonials — the badge figures (every submitted review counts) and the public
     * quotes (fully gated), served from a snapshot rebuilt at most every 24 hours: this endpoint never
     * counts or joins per request. Empty quotes are a normal answer — the frontend hides the section.
     */
    @GetMapping("/testimonials")
    StorefrontTestimonialsView homepageTestimonials() {
        return StorefrontTestimonialsView.from(testimonials.current());
    }

    /** The published reviews for the homepage, newest first ({@code limit} capped server-side). */
    @GetMapping
    List<StorefrontReviewView> publishedReviews(@RequestParam(defaultValue = "12") int limit) {
        return queries.publishedReviews(limit).stream().map(StorefrontReviewView::from).toList();
    }

    /** Rating aggregate for one excursion — what the storefront card and detail page show. */
    @GetMapping("/stats/excursions/{excursionId}")
    ReviewQueries.ReviewStats excursionStats(@PathVariable UUID excursionId) {
        return queries.statsForExcursion(excursionId);
    }

    /**
     * One page of an excursion's publicly visible reviews (full gate) that carry a comment, newest first —
     * the detail page's review cards. Keyed by the slug frozen on the review, the identity the storefront
     * already has. The default is the three the page shows; {@code size} is capped server-side, and silent
     * ratings never appear here at all — {@code /stats/excursions/{id}} is what counts every submission.
     */
    @GetMapping("/excursions/{slug}")
    ReviewQueries.ExcursionReviewsPage excursionReviews(@PathVariable String slug,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "3") int size) {
        return queries.publishedReviewsForExcursion(slug, page, size);
    }

    /**
     * Average per review point over every submitted review of the excursion — the detail page's breakdown
     * bars. Real figures only; an excursion nobody has reviewed returns an empty list.
     */
    @GetMapping("/excursions/{slug}/breakdown")
    List<ReviewQueries.PointAverage> excursionBreakdown(@PathVariable String slug) {
        return queries.pointBreakdownForExcursion(slug);
    }

    /** The "Not Just Tours" website score — the platform rating across every submitted review. */
    @GetMapping("/stats/website")
    ReviewQueries.ReviewStats websiteStats() {
        return queries.websiteStats();
    }
}
