package com.example.demo.review.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.language.Language;
import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.external.CatalogGateway;
import com.example.demo.review.internal.external.ExcursionRefGateway;
import com.example.demo.review.internal.external.FulfilmentGateway;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the lazy get-or-open over mocked gateways and the in-memory repository — the pull-based
 * successor of the deleted completion listener's tests: a completed, owned excursion booking opens one
 * review with the frozen subject and points; every way it can be wrong folds into {@code NothingToReview};
 * a second visit returns the row the first one minted, without asking fulfilment again.
 */
class OpenExcursionReviewUseCaseTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final UUID EXCURSION = UUID.randomUUID();
    private static final UUID LIVE_ROW = UUID.randomUUID();
    private static final UUID POINT = UUID.randomUUID();

    private final ReviewUseCasesTest.InMemoryReviews reviews = new ReviewUseCasesTest.InMemoryReviews();
    private final FulfilmentGateway fulfilment = mock(FulfilmentGateway.class);
    private final CatalogGateway catalog = mock(CatalogGateway.class);
    private final ExcursionRefGateway excursionRefs = mock(ExcursionRefGateway.class);
    private final OpenExcursionReviewUseCase open = new OpenExcursionReviewUseCase(
            reviews, new RegisterReviewUseCase(reviews), fulfilment, catalog, excursionRefs);

    private void reviewableSubject(String reference) {
        when(fulfilment.excursionSubject(reference, OWNER)).thenReturn(Optional.of(
                new FulfilmentGateway.ExcursionSubject(true, EXCURSION, "sunset-cruise", SUPPLIER)));
    }

    @Test
    void aCompletedBookingOpensOneReviewWithFrozenSubjectAndPoints() {
        reviewableSubject("BKG-LZ-0001");
        when(catalog.forExcursion(EXCURSION)).thenReturn(Optional.of(
                new CatalogGateway.ExcursionFacts(List.of(POINT), LIVE_ROW, "sunset-cruise", SUPPLIER)));
        when(excursionRefs.snapshots(List.of(POINT))).thenReturn(List.of(
                new ReviewPointSnapshot(POINT, "guide", new Translated<>(Map.of(Language.ENGLISH, "Guide")), null)));

        ExcursionReview review = (ExcursionReview) open.execute("BKG-LZ-0001", OWNER);

        assertThat(review.ownerId()).isEqualTo(OWNER);
        assertThat(review.excursionId()).isEqualTo(EXCURSION);
        assertThat(review.excursionSlug()).isEqualTo("sunset-cruise");
        assertThat(review.liveExcursionId()).isEqualTo(LIVE_ROW);
        assertThat(review.supplierId()).isEqualTo(SUPPLIER);
        assertThat(review.reviewPointIds()).containsExactly(POINT);
        assertThat(review.status()).isEqualTo(Review.Status.OPEN);
        assertThat(reviews.count()).isEqualTo(1);
    }

    @Test
    void aSecondVisitReturnsTheSameRowWithoutAskingFulfilmentAgain() {
        reviewableSubject("BKG-LZ-0002");
        when(catalog.forExcursion(EXCURSION)).thenReturn(Optional.empty());

        Review first = open.execute("BKG-LZ-0002", OWNER);
        Review second = open.execute("BKG-LZ-0002", OWNER);

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(reviews.count()).isEqualTo(1);
        verify(fulfilment, times(1)).excursionSubject("BKG-LZ-0002", OWNER);
    }

    @Test
    void anUnknownOrForeignBookingIsNothingToReview() {
        when(fulfilment.excursionSubject("BKG-LZ-0003", OWNER)).thenReturn(Optional.empty());

        assertThatExceptionOfType(ReviewException.NothingToReview.class)
                .isThrownBy(() -> open.execute("BKG-LZ-0003", OWNER))
                .withMessageContaining("BKG-LZ-0003");
        assertThat(reviews.count()).isZero();
    }

    @Test
    void aTripNotYetCompletedIsNothingToReview() {
        when(fulfilment.excursionSubject("BKG-LZ-0004", OWNER)).thenReturn(Optional.of(
                new FulfilmentGateway.ExcursionSubject(false, EXCURSION, "sunset-cruise", SUPPLIER)));

        assertThatExceptionOfType(ReviewException.NothingToReview.class)
                .isThrownBy(() -> open.execute("BKG-LZ-0004", OWNER));
        assertThat(reviews.count()).isZero();
    }

    @Test
    void aCompletedTripWithoutASupplierIsNothingToReview() {
        when(fulfilment.excursionSubject("BKG-LZ-0005", OWNER)).thenReturn(Optional.of(
                new FulfilmentGateway.ExcursionSubject(true, EXCURSION, "sunset-cruise", null)));

        assertThatExceptionOfType(ReviewException.NothingToReview.class)
                .isThrownBy(() -> open.execute("BKG-LZ-0005", OWNER));
        assertThat(reviews.count()).isZero();
    }

    @Test
    void aTransferLegZeroRowIsNotHandedBackAsAnExcursionReview() {
        // A transfer's first leg sits at the same (reference, 0) key — the excursion path must refuse it,
        // or a transfer booking's /booking/{ref} GET would dress a TransferReview up as an excursion one.
        reviews.save(com.example.demo.review.internal.domain.TransferReview.open(
                "BKG-LZ-0008", 0, OWNER, UUID.randomUUID(), SUPPLIER, null, List.of()));
        when(fulfilment.excursionSubject("BKG-LZ-0008", OWNER)).thenReturn(Optional.empty());

        assertThatExceptionOfType(ReviewException.NothingToReview.class)
                .isThrownBy(() -> open.execute("BKG-LZ-0008", OWNER));
        assertThat(reviews.count()).isEqualTo(1);
    }

    @Test
    void anExistingRowOwnedBySomeoneElseIsNothingToReview() {
        reviewableSubject("BKG-LZ-0006");
        when(catalog.forExcursion(EXCURSION)).thenReturn(Optional.empty());
        open.execute("BKG-LZ-0006", OWNER);

        assertThatExceptionOfType(ReviewException.NothingToReview.class)
                .isThrownBy(() -> open.execute("BKG-LZ-0006", UUID.randomUUID()));
    }

    @Test
    void anExcursionCatalogNoLongerKnowsStillOpensWithoutFacts() {
        reviewableSubject("BKG-LZ-0007");
        when(catalog.forExcursion(EXCURSION)).thenReturn(Optional.empty());

        ExcursionReview review = (ExcursionReview) open.execute("BKG-LZ-0007", OWNER);

        assertThat(review.liveExcursionId()).isNull();
        assertThat(review.reviewPoints()).isEmpty();
    }
}
