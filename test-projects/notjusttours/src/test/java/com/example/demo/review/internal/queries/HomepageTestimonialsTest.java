package com.example.demo.review.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.language.Language;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.external.CatalogGateway;
import com.example.demo.review.internal.external.IamGateway;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The snapshot holder's whole promise: the storefront never counts, joins or resolves per request — one
 * rebuild every 24 hours, everything derived from it, all edges pinned with a hand-held clock.
 */
class HomepageTestimonialsTest {

    private static final Instant NOW = Instant.parse("2026-08-01T10:00:00Z");
    private static final UUID EXCURSION = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();

    private final ReviewReadRepository repository = mock(ReviewReadRepository.class);
    private final IamGateway iam = mock(IamGateway.class);
    private final CatalogGateway catalog = mock(CatalogGateway.class);
    private final AtomicReference<Instant> tick = new AtomicReference<>(NOW);
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return tick.get();
        }
    };

    private HomepageTestimonials testimonials;

    @BeforeEach
    void setUp() {
        testimonials = new HomepageTestimonials(repository, iam, catalog, clock);
        when(repository.countByStatus(Review.Status.SUBMITTED)).thenReturn(7L);
        when(repository.averagePlatform(Review.Status.SUBMITTED)).thenReturn(4.6);
        when(repository.findPublished(any(), anyCollection(), any())).thenReturn(List.of());
    }

    /** A gated, submitted review as the repository would deliver it. */
    private ExcursionReview reviewWith(String comment, String websiteComment, boolean showName,
            Language approvedIn) {
        ExcursionReview review = ExcursionReview.open("BKG-" + UUID.randomUUID(), OWNER, EXCURSION,
                "old-frozen-slug", null, UUID.randomUUID(), List.of());
        review.submit(Map.of(), 5, comment, 4, websiteComment, true, showName);
        if (comment != null || websiteComment != null) {
            review.approveText(approvedIn);
        }
        review.publish();
        return review;
    }

    // ── the cache is the point ───────────────────────────────────────────────────

    @Test
    void aSecondReadInsideTheDayTouchesNothing() {
        testimonials.current();
        testimonials.current();
        testimonials.current();

        verify(repository, times(1)).countByStatus(any());
        verify(repository, times(1)).averagePlatform(any());
        verify(repository, times(1)).findPublished(any(), anyCollection(), any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    void theDayTurningRebuildsExactlyOnce() {
        testimonials.current();
        tick.set(NOW.plus(Duration.ofHours(23)));
        testimonials.current();                       // still inside the day — cached
        verify(repository, times(1)).countByStatus(any());

        tick.set(NOW.plus(Duration.ofHours(24)));     // the TTL edge: exactly 24h old is stale
        testimonials.current();
        testimonials.current();
        verify(repository, times(2)).countByStatus(any());
    }

    // ── what a rebuild derives ───────────────────────────────────────────────────

    @Test
    void aReviewYieldsUpToTwoQuotesEachKindCorrectlyAttributed() {
        when(repository.findPublished(any(), anyCollection(), any())).thenReturn(List.of(
                reviewWith("Magical day", "Booking was easy", false, Language.ENGLISH),
                reviewWith("Nur der Ausflug", null, false, Language.GERMAN),
                reviewWith(null, "Nur die Website", false, Language.GERMAN),
                reviewWith(null, null, false, null)));

        HomepageTestimonials.Snapshot snapshot = testimonials.current();

        assertThat(snapshot.reviewCount()).isEqualTo(7);
        assertThat(snapshot.averageRating()).isEqualTo(4.6);
        assertThat(snapshot.quotes()).hasSize(4);   // 2 + 1 + 1 + 0 — the textless review yields none
        assertThat(snapshot.quotes().get(0).kind()).isEqualTo(HomepageTestimonials.QuoteKind.EXCURSION);
        assertThat(snapshot.quotes().get(0).text()).isEqualTo("Magical day");
        assertThat(snapshot.quotes().get(0).rating()).isEqualTo(5);       // the excursion's own rating
        assertThat(snapshot.quotes().get(0).language()).isEqualTo("en");
        assertThat(snapshot.quotes().get(1).kind()).isEqualTo(HomepageTestimonials.QuoteKind.WEBSITE);
        assertThat(snapshot.quotes().get(1).text()).isEqualTo("Booking was easy");
        assertThat(snapshot.quotes().get(1).rating()).isEqualTo(4);       // the platform rating
        assertThat(snapshot.quotes().get(2).text()).isEqualTo("Nur der Ausflug");
        assertThat(snapshot.quotes().get(2).language()).isEqualTo("de");
        assertThat(snapshot.quotes().get(3).kind()).isEqualTo(HomepageTestimonials.QuoteKind.WEBSITE);
        assertThat(snapshot.quotes().get(3).text()).isEqualTo("Nur die Website");
    }

    @Test
    void theExcursionLinkFollowsCatalogsCurrentTruthNotTheFrozenSlug() {
        when(repository.findPublished(any(), anyCollection(), any()))
                .thenReturn(List.of(reviewWith("Great", null, false, Language.ENGLISH)));
        when(catalog.liveExcursion(EXCURSION)).thenReturn(Optional.of(new CatalogGateway.LiveExcursion(
                "current-slug", new Translated<>(Map.of(Language.ENGLISH, "Desert Safari")))));

        HomepageTestimonials.Quote quote = testimonials.current().quotes().get(0);
        assertThat(quote.excursionSlug()).isEqualTo("current-slug");      // never "old-frozen-slug"
        assertThat(quote.excursionTitle().get(Language.ENGLISH)).isEqualTo("Desert Safari");
    }

    @Test
    void anOffSaleExcursionKeepsItsQuoteButLosesTheLink() {
        when(repository.findPublished(any(), anyCollection(), any()))
                .thenReturn(List.of(reviewWith("Great", null, false, Language.ENGLISH)));
        when(catalog.liveExcursion(EXCURSION)).thenReturn(Optional.empty());

        HomepageTestimonials.Quote quote = testimonials.current().quotes().get(0);
        assertThat(quote.text()).isEqualTo("Great");
        assertThat(quote.excursionSlug()).isNull();
        assertThat(quote.excursionTitle()).isNull();
    }

    // ── the author's name ────────────────────────────────────────────────────────

    @Test
    void theNameShowsOnlyWithConsent() {
        // The "First L." shortening itself is the gateway's job and pinned in IamGatewayTest; what the
        // holder owes is the CONSENT gate — no consent, no lookup, no name.
        when(repository.findPublished(any(), anyCollection(), any())).thenReturn(List.of(
                reviewWith("consented", null, true, Language.ENGLISH),
                reviewWith("declined", null, false, Language.ENGLISH)));
        when(iam.publicAuthorName(OWNER)).thenReturn("Marie L.");

        List<HomepageTestimonials.Quote> quotes = testimonials.current().quotes();
        assertThat(quotes.get(0).authorName()).isEqualTo("Marie L.");
        assertThat(quotes.get(1).authorName()).as("no consent — Anonymous").isNull();
        verify(iam, times(1)).publicAuthorName(any());   // the declined review never reaches iam
    }

    // ── the cap ──────────────────────────────────────────────────────────────────

    @Test
    void quotesAreCappedHoweverManyReviewsQualify() {
        List<Review> many = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            many.add(reviewWith("comment " + i, "website " + i, false, Language.ENGLISH));
        }
        when(repository.findPublished(any(), anyCollection(), any())).thenReturn(many);

        assertThat(testimonials.current().quotes()).hasSize(HomepageTestimonials.QUOTE_CAP);
    }
}
