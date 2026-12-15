package com.example.demo.review.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.Review.Status;
import com.example.demo.review.internal.domain.Review.TextModeration;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.external.FulfilmentGateway;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the application use cases over an in-memory repository: registration idempotency for both
 * subtypes, the submit ownership check (foreign = indistinguishable from unknown), the fulfilment stamp on
 * an excursion submit, and the moderation/publication command routing incl. the consent guard surfacing.
 */
class ReviewUseCasesTest {

    /** Minimal in-memory port — enough for the use cases' load/save/lookup/sweep patterns. */
    static final class InMemoryReviews implements ReviewRepository {
        private final Map<UUID, Review> byId = new HashMap<>();

        @Override
        public Review save(Review review) {
            byId.put(review.id(), review);
            return review;
        }

        @Override
        public Optional<Review> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<Review> findByBookingReferenceAndLegIndex(String bookingReference, int legIndex) {
            return byId.values().stream()
                    .filter(r -> r.bookingReference().equals(bookingReference) && r.legIndex() == legIndex)
                    .findFirst();
        }

        @Override
        public int deleteSeededForExcursion(UUID excursionId) {
            return delete(r -> r.isAdminSeeded() && r instanceof ExcursionReview e
                    && excursionId.equals(e.excursionId()));
        }

        @Override
        public int deleteAllSeeded() {
            return delete(Review::isAdminSeeded);
        }

        @Override
        public List<UUID> seededExcursionIds() {
            return byId.values().stream()
                    .filter(Review::isAdminSeeded)
                    .filter(r -> r instanceof ExcursionReview)
                    .map(r -> ((ExcursionReview) r).excursionId())
                    .distinct()
                    .toList();
        }

        private int delete(java.util.function.Predicate<Review> which) {
            List<UUID> gone = byId.values().stream().filter(which).map(Review::id).toList();
            gone.forEach(byId::remove);
            return gone.size();
        }

        java.util.Collection<Review> all() {
            return byId.values();
        }

        int count() {
            return byId.size();
        }
    }

    private static final UUID OWNER = UUID.randomUUID();

    private final InMemoryReviews reviews = new InMemoryReviews();
    private final FulfilmentGateway fulfilment = mock(FulfilmentGateway.class);
    private final RegisterReviewUseCase register = new RegisterReviewUseCase(reviews);
    private final SubmitReviewUseCase submit = new SubmitReviewUseCase(reviews, fulfilment, event -> { });
    private final com.example.demo.review.internal.queries.HomepageTestimonials testimonials =
            org.mockito.Mockito.mock(com.example.demo.review.internal.queries.HomepageTestimonials.class);
    private final ModerateReviewTextUseCase moderate = new ModerateReviewTextUseCase(reviews, testimonials);
    private final SetReviewPublicationUseCase publication = new SetReviewPublicationUseCase(reviews, testimonials);

    private Review registeredReview(String bookingReference) {
        register.execute(new RegisterReviewUseCase.OpenExcursionReview(bookingReference, OWNER,
                UUID.randomUUID(), "sunset-cruise", null, UUID.randomUUID(), List.of()));
        return reviews.findByBookingReferenceAndLegIndex(bookingReference, Review.EXCURSION_LEG).orElseThrow();
    }

    // ── register ─────────────────────────────────────────────────────────────────

    @Test
    void registerOpensOneReviewPerSubjectAndDuplicateDeliveryIsANoOp() {
        RegisterReviewUseCase.OpenTransferLegReview leg = new RegisterReviewUseCase.OpenTransferLegReview(
                "BKG-UC-0002", 1, OWNER, UUID.randomUUID(), UUID.randomUUID(), null, List.of());

        register.execute(leg);
        register.execute(leg);

        assertThat(reviews.count()).isEqualTo(1);
        Review opened = reviews.findByBookingReferenceAndLegIndex("BKG-UC-0002", 1).orElseThrow();
        assertThat(opened.status()).isEqualTo(Status.OPEN);
    }

    @Test
    void excursionAndTransferLegOfTheSameBookingAreDistinctSubjects() {
        register.execute(new RegisterReviewUseCase.OpenTransferLegReview(
                "BKG-UC-0004", 0, OWNER, UUID.randomUUID(), UUID.randomUUID(), null, List.of()));
        register.execute(new RegisterReviewUseCase.OpenTransferLegReview(
                "BKG-UC-0004", 1, OWNER, UUID.randomUUID(), UUID.randomUUID(), null, List.of()));

        assertThat(reviews.count()).isEqualTo(2);
    }

    // ── submit ───────────────────────────────────────────────────────────────────

    @Test
    void theOwnerSubmitsTheirReview() {
        Review review = registeredReview("BKG-UC-0001");

        submit.execute(new SubmitReviewUseCase.Command(review.id(), OWNER, Map.of(), 5,
                "wonderful", 5, null, true, false));

        Review submitted = reviews.findById(review.id()).orElseThrow();
        assertThat(submitted.status()).isEqualTo(Status.SUBMITTED);
        assertThat(submitted.textModeration()).isEqualTo(TextModeration.PENDING);
        assertThat(submitted.consentToPublish()).isTrue();
    }

    @Test
    void anExcursionSubmitStampsTheOverallRatingOntoFulfilment() {
        Review review = registeredReview("BKG-UC-0005");

        submit.execute(new SubmitReviewUseCase.Command(review.id(), OWNER, Map.of(), 4, null, 5, null, false, false));

        verify(fulfilment).recordExcursionReviewed("BKG-UC-0005", 4);
    }

    @Test
    void aTransferLegSubmitNeverTouchesFulfilment() {
        register.execute(new RegisterReviewUseCase.OpenTransferLegReview(
                "BKG-UC-0006", 0, OWNER, UUID.randomUUID(), UUID.randomUUID(), null, List.of()));
        Review leg = reviews.findByBookingReferenceAndLegIndex("BKG-UC-0006", 0).orElseThrow();

        submit.execute(new SubmitReviewUseCase.Command(leg.id(), OWNER, Map.of(), 3, null, 3, null, false, false));

        verifyNoInteractions(fulfilment);
    }

    @Test
    void aRefusedSubmitNeverStamps() {
        Review review = registeredReview("BKG-UC-0007");
        submit.execute(new SubmitReviewUseCase.Command(review.id(), OWNER, Map.of(), 5, null, 5, null, false, false));

        assertThatIllegalStateException()
                .isThrownBy(() -> submit.execute(new SubmitReviewUseCase.Command(review.id(), OWNER,
                        Map.of(), 1, null, 1, null, false, false)));

        verify(fulfilment).recordExcursionReviewed("BKG-UC-0007", 5); // the first submit's stamp, and only it
    }

    @Test
    void aForeignReviewLooksLikeAnUnknownOne() {
        Review review = registeredReview("BKG-UC-0001");

        assertThatExceptionOfType(ReviewException.ReviewNotFound.class)
                .isThrownBy(() -> submit.execute(new SubmitReviewUseCase.Command(review.id(),
                        UUID.randomUUID(), Map.of(), 5, null, 5, null, false, false)))
                .withMessageContaining("No review");
        assertThatExceptionOfType(ReviewException.ReviewNotFound.class)
                .isThrownBy(() -> submit.execute(new SubmitReviewUseCase.Command(UUID.randomUUID(),
                        OWNER, Map.of(), 5, null, 5, null, false, false)))
                .withMessageContaining("No review");
    }

    // ── moderation & publication ─────────────────────────────────────────────────

    @Test
    void moderationRoutesToTheAggregate() {
        Review review = registeredReview("BKG-UC-0001");
        submit.execute(new SubmitReviewUseCase.Command(review.id(), OWNER, Map.of(), 4, "text", 4, null, true, false));
        UUID admin = UUID.randomUUID();

        moderate.execute(new ModerateReviewTextUseCase.Reject(review.id(), admin));
        assertThat(reviews.findById(review.id()).orElseThrow().textModeration())
                .isEqualTo(TextModeration.REJECTED);

        moderate.execute(new ModerateReviewTextUseCase.Approve(review.id(), admin, com.example.demo.language.Language.ENGLISH));
        assertThat(reviews.findById(review.id()).orElseThrow().textModeration())
                .isEqualTo(TextModeration.APPROVED);
    }

    @Test
    void publicationRespectsTheConsentGuard() {
        Review noConsent = registeredReview("BKG-UC-0001");
        submit.execute(new SubmitReviewUseCase.Command(noConsent.id(), OWNER, Map.of(), 4, null, 4, null, false, false));
        UUID admin = UUID.randomUUID();

        assertThatIllegalStateException()
                .isThrownBy(() -> publication.execute(new SetReviewPublicationUseCase.Publish(noConsent.id(), admin)))
                .withMessageContaining("did not consent");

        Review consented = registeredReview("BKG-UC-0003");
        submit.execute(new SubmitReviewUseCase.Command(consented.id(), OWNER, Map.of(), 5, null, 5, null, true, false));

        publication.execute(new SetReviewPublicationUseCase.Publish(consented.id(), admin));
        assertThat(reviews.findById(consented.id()).orElseThrow().isPubliclyVisible()).isTrue();

        publication.execute(new SetReviewPublicationUseCase.Hide(consented.id(), admin));
        assertThat(reviews.findById(consented.id()).orElseThrow().isPubliclyVisible()).isFalse();
    }
}
