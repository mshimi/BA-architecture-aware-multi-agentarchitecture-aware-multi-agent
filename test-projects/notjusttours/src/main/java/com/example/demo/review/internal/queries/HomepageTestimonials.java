package com.example.demo.review.internal.queries;

import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.external.CatalogGateway;
import com.example.demo.review.internal.external.IamGateway;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The homepage's testimonials, held as a snapshot rebuilt at most once every 24 hours — the requirement is
 * explicit: the storefront must never count reviews or resolve names per request.
 *
 * <p><strong>Why a hand-rolled holder and not {@code @Cacheable}.</strong> The application's Caffeine spec
 * is one global 30-minute TTL, and defining a custom {@code CacheManager} to carve out a 24-hour cache
 * would silently defeat the {@code spring.cache.type=none} override every test relies on. An
 * {@link AtomicReference} plus the injected {@link Clock} does exactly what is asked, and a fixed clock can
 * pin every edge in a unit test.
 *
 * <p>What a rebuild does — all cross-module work happens HERE, never per request:
 * <ul>
 *   <li>the badge figures follow {@code websiteStats()}'s policy (every SUBMITTED review counts, gated or
 *       not — the customer completed a review, that is a fact);</li>
 *   <li>quote candidates reuse the fully-gated {@code findPublished} read (submitted + consent + admin
 *       published + text cleared), newest first;</li>
 *   <li>a review yields up to TWO quotes — its excursion {@code comment} (attributed to the excursion,
 *       linked only while catalog says it is live right now) and its {@code websiteComment} (attributed to
 *       the platform);</li>
 *   <li>the author renders as a name only where the customer said so at submit ({@code showName}), resolved
 *       through iam and shortened to "First L." — otherwise null, and the storefront shows its Anonymous
 *       placeholder.</li>
 * </ul>
 *
 * <p>Worst-case staleness is this TTL plus the frontend's own 24h fetch cache (≈48h) — accepted by design;
 * an event-driven eviction on publish/hide is a possible later refinement, deliberately not built now.
 */
@Component
public class HomepageTestimonials {

    static final Duration TTL = Duration.ofHours(24);

    /** Published rows scanned per rebuild — each can yield two quotes, so this comfortably feeds the cap. */
    static final int CANDIDATE_CAP = 60;

    /** Quotes kept in the snapshot — enough for the client to language-filter across twelve languages. */
    static final int QUOTE_CAP = 24;

    private static final Set<Review.TextModeration> CLEARED_TEXT =
            Set.of(Review.TextModeration.NOT_NEEDED, Review.TextModeration.APPROVED);

    /** What a quote is about — the excursion the customer took, or the platform itself. */
    public enum QuoteKind { EXCURSION, WEBSITE }

    /** The whole cached payload: the badge figures and the quote candidates, newest first. */
    public record Snapshot(long reviewCount, Double averageRating, List<Quote> quotes) {
    }

    /**
     * One public quote. {@code language} is the admin's judgment at approval (ISO code, null on legacy
     * approvals); {@code authorName} is null without the customer's consent → Anonymous placeholder;
     * {@code excursionTitle}/{@code excursionSlug} are non-null only while the excursion is live right now.
     */
    public record Quote(UUID reviewId, QuoteKind kind, int rating, String text, String language,
            String authorName, Translated<String> excursionTitle, String excursionSlug, Instant submittedAt) {
    }

    private record Timed(Snapshot snapshot, Instant computedAt) {
    }

    private final AtomicReference<Timed> cache = new AtomicReference<>();

    private final ReviewReadRepository repository;
    private final IamGateway iam;
    private final CatalogGateway catalog;
    private final Clock clock;

    HomepageTestimonials(ReviewReadRepository repository, IamGateway iam, CatalogGateway catalog, Clock clock) {
        this.repository = repository;
        this.iam = iam;
        this.catalog = catalog;
        this.clock = clock;
    }

    /** The current snapshot — served from memory; rebuilt only when older than {@link #TTL}. */
    @Transactional(readOnly = true)
    public Snapshot current() {
        Instant now = clock.instant();
        Timed held = cache.get();
        if (held != null && held.computedAt().plus(TTL).isAfter(now)) {
            return held.snapshot();
        }
        synchronized (cache) {
            held = cache.get();
            if (held != null && held.computedAt().plus(TTL).isAfter(now)) {
                return held.snapshot();
            }
            Snapshot rebuilt = rebuild();
            cache.set(new Timed(rebuilt, now));
            return rebuilt;
        }
    }

    /**
     * Drop the snapshot — the next read rebuilds. Not called by any schedule (the TTL is the schedule);
     * exists for tests, and for a future admin-triggered refresh if 24 hours ever feels long after a
     * publish. Deliberately not wired to publish/hide events yet — see the class Javadoc.
     */
    public void evict() {
        cache.set(null);
    }

    private Snapshot rebuild() {
        long count = repository.countByStatus(Review.Status.SUBMITTED);
        Double average = repository.averagePlatform(Review.Status.SUBMITTED);
        List<Review> published = repository.findPublished(Review.Status.SUBMITTED, CLEARED_TEXT,
                PageRequest.of(0, CANDIDATE_CAP));

        List<Quote> quotes = new ArrayList<>();
        for (Review review : published) {
            if (quotes.size() >= QUOTE_CAP) {
                break;
            }
            String authorName = resolveAuthor(review);
            String language = review.textLanguage() == null ? null : review.textLanguage().code();
            if (review.comment() != null && review instanceof ExcursionReview excursion) {
                CatalogGateway.LiveExcursion live = catalog.liveExcursion(excursion.excursionId()).orElse(null);
                quotes.add(new Quote(review.id(), QuoteKind.EXCURSION, review.overallRating(),
                        review.comment(), language, authorName,
                        live == null ? null : live.title(), live == null ? null : live.slug(),
                        review.submittedAt()));
            }
            if (quotes.size() < QUOTE_CAP && review.websiteComment() != null) {
                quotes.add(new Quote(review.id(), QuoteKind.WEBSITE, review.platformRating(),
                        review.websiteComment(), language, authorName, null, null, review.submittedAt()));
            }
        }
        return new Snapshot(count, average, List.copyOf(quotes));
    }

    /** "First L." where the customer consented and iam still knows a name — null otherwise (Anonymous). */
    private String resolveAuthor(Review review) {
        return review.showName() ? iam.publicAuthorName(review.ownerId()) : null;
    }
}
