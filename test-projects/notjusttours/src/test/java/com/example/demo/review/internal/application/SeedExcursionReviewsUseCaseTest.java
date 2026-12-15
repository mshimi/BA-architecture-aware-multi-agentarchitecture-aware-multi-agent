package com.example.demo.review.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.language.Language;
import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.external.CatalogGateway;
import com.example.demo.review.internal.external.ExcursionRefGateway;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The seeding batch over mocked gateways and the in-memory repository: every row lands submitted,
 * published, visible and marked seeded with the frozen subject; the batch mean equals the target exactly
 * (to rounding); sweeping removes exactly the seeded rows of the asked-for excursion and never a
 * customer's; unknown/supplier-less excursions refuse.
 */
class SeedExcursionReviewsUseCaseTest {

    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID EXCURSION = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final UUID POINT = UUID.randomUUID();

    private final ReviewUseCasesTest.InMemoryReviews reviews = new ReviewUseCasesTest.InMemoryReviews();
    private final CatalogGateway catalog = mock(CatalogGateway.class);
    private final ExcursionRefGateway excursionRefs = mock(ExcursionRefGateway.class);
    private final List<Object> published = new java.util.ArrayList<>();
    private final com.example.demo.review.internal.queries.HomepageTestimonials testimonials =
            org.mockito.Mockito.mock(com.example.demo.review.internal.queries.HomepageTestimonials.class);
    private final SeedExcursionReviewsUseCase seed =
            new SeedExcursionReviewsUseCase(reviews, catalog, excursionRefs, published::add, testimonials);
    private final RemoveSeededReviewsUseCase remove =
            new RemoveSeededReviewsUseCase(reviews, published::add, testimonials);

    private void knownExcursion() {
        when(catalog.forExcursion(EXCURSION)).thenReturn(Optional.of(
                new CatalogGateway.ExcursionFacts(List.of(POINT), UUID.randomUUID(), "sunset-cruise", SUPPLIER)));
        when(excursionRefs.snapshots(List.of(POINT))).thenReturn(List.of(new ReviewPointSnapshot(
                POINT, "guide", new Translated<>(Map.of(Language.ENGLISH, "Guide")), null)));
    }

    @Test
    void seedsTheBatchSubmittedPublishedVisibleAndMarked() {
        knownExcursion();

        int created = seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 25, 4.4, ADMIN));

        assertThat(created).isEqualTo(25);
        assertThat(reviews.count()).isEqualTo(25);
        assertThat(reviews.all()).allSatisfy(review -> {
            ExcursionReview seeded = (ExcursionReview) review;
            assertThat(seeded.isAdminSeeded()).isTrue();
            assertThat(seeded.status()).isEqualTo(Review.Status.SUBMITTED);
            assertThat(seeded.isPubliclyVisible()).isTrue();
            // A seeded row's "owner" is the admin who minted it — its quote must render Anonymous.
            assertThat(seeded.showName()).isFalse();
            assertThat(seeded.textModeration()).isEqualTo(Review.TextModeration.NOT_NEEDED);
            assertThat(seeded.excursionId()).isEqualTo(EXCURSION);
            assertThat(seeded.excursionSlug()).isEqualTo("sunset-cruise");
            assertThat(seeded.supplierId()).isEqualTo(SUPPLIER);
            assertThat(seeded.ownerId()).isEqualTo(ADMIN);
            assertThat(seeded.bookingReference()).startsWith("SEED-");
            assertThat(seeded.pointRatings()).containsKey(POINT);
            assertThat(seeded.submittedAt()).isNotNull();
        });
    }

    @Test
    void theBatchMeanHitsTheTargetExactly() {
        knownExcursion();
        seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 200, 4.6, ADMIN));

        double mean = reviews.all().stream().mapToInt(Review::overallRating).average().orElseThrow();
        assertThat(Math.round(mean * 200)).isEqualTo(Math.round(4.6 * 200));
        assertThat(reviews.all()).allSatisfy(r ->
                assertThat(r.overallRating()).isBetween(1, 5));
    }

    @Test
    void scatterIsExactEvenAtTheEdges() {
        assertThat(SeedExcursionReviewsUseCase.scatter(10, 5.0, new Random(7)))
                .containsOnly(5);
        assertThat(SeedExcursionReviewsUseCase.scatter(10, 1.0, new Random(7)))
                .containsOnly(1);
        List<Integer> mid = SeedExcursionReviewsUseCase.scatter(101, 3.7, new Random(7));
        assertThat(mid.stream().mapToInt(Integer::intValue).sum()).isEqualTo(Math.round(3.7 * 101));
    }

    @Test
    void unknownExcursionAndMissingSupplierRefuse() {
        when(catalog.forExcursion(EXCURSION)).thenReturn(Optional.empty());
        assertThatExceptionOfType(ReviewException.SeedingRefused.class)
                .isThrownBy(() -> seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 5, 4.0, ADMIN)));

        when(catalog.forExcursion(EXCURSION)).thenReturn(Optional.of(
                new CatalogGateway.ExcursionFacts(List.of(), null, "sunset-cruise", null)));
        assertThatExceptionOfType(ReviewException.SeedingRefused.class)
                .isThrownBy(() -> seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 5, 4.0, ADMIN)));
        assertThat(reviews.count()).isZero();
    }

    @Test
    void boundsAreEnforced() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 0, 4.0, ADMIN)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 1001, 4.0, ADMIN)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 5, 0.9, ADMIN)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 5, 5.1, ADMIN)));
    }

    @Test
    void seedingAndSweepingAnnounceTheRatingChangeToCatalog() {
        knownExcursion();
        seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 3, 4.0, ADMIN));
        assertThat(published)
                .containsExactly(new com.example.demo.catalog.ExcursionRatingSource.Changed(EXCURSION));

        published.clear();
        remove.removeAll();
        assertThat(published)
                .containsExactly(new com.example.demo.catalog.ExcursionRatingSource.Changed(EXCURSION));

        // Sweeping where nothing is seeded announces nothing — no pointless recompute.
        published.clear();
        remove.removeForExcursion(EXCURSION);
        assertThat(published).isEmpty();
    }

    @Test
    void sweepingTakesOnlySeededRowsOfTheAskedExcursionAndAllOnDemand() {
        knownExcursion();
        UUID otherExcursion = UUID.randomUUID();
        when(catalog.forExcursion(otherExcursion)).thenReturn(Optional.of(
                new CatalogGateway.ExcursionFacts(List.of(), null, "quad-safari", SUPPLIER)));
        when(excursionRefs.snapshots(List.of())).thenReturn(List.of());

        // A real customer's review of the same excursion — must survive every sweep.
        reviews.save(ExcursionReview.open("BKG-REAL", UUID.randomUUID(), EXCURSION, "sunset-cruise",
                null, SUPPLIER, List.of()));
        seed.execute(new SeedExcursionReviewsUseCase.Command(EXCURSION, 10, 4.5, ADMIN));
        seed.execute(new SeedExcursionReviewsUseCase.Command(otherExcursion, 5, 3.0, ADMIN));

        assertThat(remove.removeForExcursion(EXCURSION)).isEqualTo(10);
        assertThat(reviews.count()).isEqualTo(6); // the customer's + the other excursion's 5

        assertThat(remove.removeAll()).isEqualTo(5);
        assertThat(reviews.count()).isEqualTo(1);
        assertThat(reviews.findByBookingReferenceAndLegIndex("BKG-REAL", Review.EXCURSION_LEG)).isPresent();
    }
}
