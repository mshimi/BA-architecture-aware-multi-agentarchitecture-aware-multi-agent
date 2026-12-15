package com.example.demo.review.internal.web.storefront;

import com.example.demo.review.internal.queries.HomepageTestimonials;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The homepage testimonials payload — {@link HomepageTestimonials.Snapshot}, passed through 1:1. One
 * response carries the badge figures and every quote candidate; the frontend caches it for a day and
 * filters by the visitor's language client-side, so a language switch costs no request.
 */
record StorefrontTestimonialsView(long reviewCount, Double averageRating, List<QuoteView> quotes) {

    /**
     * One public quote. {@code authorName} is null where the customer did not consent to a name — the
     * frontend renders its Anonymous placeholder; {@code excursionTitle}/{@code excursionSlug} are non-null
     * only while the excursion is live right now — otherwise the quote is attributed generically, unlinked.
     */
    record QuoteView(UUID reviewId, HomepageTestimonials.QuoteKind kind, int rating, String text,
            String language, String authorName, Translated<String> excursionTitle, String excursionSlug,
            Instant submittedAt) {
    }

    static StorefrontTestimonialsView from(HomepageTestimonials.Snapshot snapshot) {
        return new StorefrontTestimonialsView(snapshot.reviewCount(), snapshot.averageRating(),
                snapshot.quotes().stream()
                        .map(quote -> new QuoteView(quote.reviewId(), quote.kind(), quote.rating(),
                                quote.text(), quote.language(), quote.authorName(), quote.excursionTitle(),
                                quote.excursionSlug(), quote.submittedAt()))
                        .toList());
    }
}
