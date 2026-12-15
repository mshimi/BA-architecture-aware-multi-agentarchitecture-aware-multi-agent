package com.example.demo.review.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.domain.TransferReview;
import com.example.demo.review.internal.external.FulfilmentGateway;
import com.example.demo.review.internal.external.TransferRefGateway;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the per-leg lazy get-or-open — the transfer twin of {@link OpenExcursionReviewUseCaseTest}.
 * Each completed leg opens its own row with the points scoped to ITS route (a round trip may run on two
 * suppliers); legs still ahead are simply absent and join on a later visit; every way the whole booking can
 * be wrong folds into {@code NothingToReview}.
 */
class OpenTransferReviewUseCaseTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID TRIP_OUT = UUID.randomUUID();
    private static final UUID TRIP_BACK = UUID.randomUUID();
    private static final UUID SUPPLIER_OUT = UUID.randomUUID();
    private static final UUID SUPPLIER_BACK = UUID.randomUUID();
    private static final UUID POINT = UUID.randomUUID();

    private final ReviewUseCasesTest.InMemoryReviews reviews = new ReviewUseCasesTest.InMemoryReviews();
    private final FulfilmentGateway fulfilment = mock(FulfilmentGateway.class);
    private final TransferRefGateway transferRefs = mock(TransferRefGateway.class);
    private final OpenTransferReviewUseCase open = new OpenTransferReviewUseCase(
            reviews, new RegisterReviewUseCase(reviews), fulfilment, transferRefs);

    private static FulfilmentGateway.TransferLeg leg(int index, boolean completed, UUID tripId, UUID supplierId,
            LocationType from, LocationType to) {
        return new FulfilmentGateway.TransferLeg(index, completed, tripId, supplierId, from, to, null);
    }

    private void subject(String reference, FulfilmentGateway.TransferLeg... legs) {
        when(fulfilment.transferSubject(reference, OWNER))
                .thenReturn(Optional.of(new FulfilmentGateway.TransferSubject(List.of(legs))));
    }

    @Test
    void everyCompletedLegOpensItsOwnRowWithItsOwnRouteScopedPoints() {
        subject("BKG-TL-0001",
                leg(0, true, TRIP_OUT, SUPPLIER_OUT, LocationType.AIRPORT, LocationType.HOTEL),
                leg(1, true, TRIP_BACK, SUPPLIER_BACK, LocationType.HOTEL, LocationType.AIRPORT));
        when(transferRefs.snapshotsForRoute(LocationType.AIRPORT, LocationType.HOTEL)).thenReturn(List.of(
                new ReviewPointSnapshot(POINT, "driver", new Translated<>(Map.of(Language.ENGLISH, "Driver")), null)));
        when(transferRefs.snapshotsForRoute(LocationType.HOTEL, LocationType.AIRPORT)).thenReturn(List.of());

        List<Review> opened = open.execute("BKG-TL-0001", OWNER);

        assertThat(opened).hasSize(2);
        TransferReview outbound = (TransferReview) opened.get(0);
        TransferReview back = (TransferReview) opened.get(1);
        assertThat(outbound.legIndex()).isZero();
        assertThat(outbound.tripId()).isEqualTo(TRIP_OUT);
        assertThat(outbound.supplierId()).isEqualTo(SUPPLIER_OUT);
        assertThat(outbound.reviewPointIds()).containsExactly(POINT);
        assertThat(back.legIndex()).isEqualTo(1);
        assertThat(back.supplierId()).isEqualTo(SUPPLIER_BACK);
        assertThat(back.reviewPoints()).isEmpty();
        assertThat(reviews.count()).isEqualTo(2);
    }

    @Test
    void aReturnStillAheadIsAbsentAndJoinsOnALaterVisit() {
        subject("BKG-TL-0002",
                leg(0, true, TRIP_OUT, SUPPLIER_OUT, null, null),
                leg(1, false, TRIP_BACK, SUPPLIER_BACK, null, null));
        when(transferRefs.snapshotsForRoute(any(), any())).thenReturn(List.of());

        List<Review> first = open.execute("BKG-TL-0002", OWNER);
        assertThat(first).hasSize(1);
        assertThat(first.getFirst().legIndex()).isZero();

        subject("BKG-TL-0002",
                leg(0, true, TRIP_OUT, SUPPLIER_OUT, null, null),
                leg(1, true, TRIP_BACK, SUPPLIER_BACK, null, null));

        List<Review> second = open.execute("BKG-TL-0002", OWNER);
        assertThat(second).hasSize(2);
        assertThat(second.get(0).id()).isEqualTo(first.getFirst().id());
        assertThat(reviews.count()).isEqualTo(2);
    }

    @Test
    void aSecondVisitReturnsTheSameRowsWithoutMintingMore() {
        subject("BKG-TL-0003", leg(0, true, TRIP_OUT, SUPPLIER_OUT, null, null));
        when(transferRefs.snapshotsForRoute(any(), any())).thenReturn(List.of());

        List<Review> first = open.execute("BKG-TL-0003", OWNER);
        List<Review> second = open.execute("BKG-TL-0003", OWNER);

        assertThat(second.getFirst().id()).isEqualTo(first.getFirst().id());
        assertThat(reviews.count()).isEqualTo(1);
    }

    @Test
    void anUnknownOrForeignBookingIsNothingToReview() {
        when(fulfilment.transferSubject("BKG-TL-0004", OWNER)).thenReturn(Optional.empty());

        assertThatExceptionOfType(ReviewException.NothingToReview.class)
                .isThrownBy(() -> open.execute("BKG-TL-0004", OWNER))
                .withMessageContaining("BKG-TL-0004");
        assertThat(reviews.count()).isZero();
    }

    @Test
    void aBookingWithNoCompletedLegYetIsNothingToReview() {
        subject("BKG-TL-0005",
                leg(0, false, TRIP_OUT, SUPPLIER_OUT, null, null),
                leg(1, false, TRIP_BACK, SUPPLIER_BACK, null, null));

        assertThatExceptionOfType(ReviewException.NothingToReview.class)
                .isThrownBy(() -> open.execute("BKG-TL-0005", OWNER));
        assertThat(reviews.count()).isZero();
    }

    @Test
    void aCompletedLegWithoutASupplierIsSkippedNotOpened() {
        subject("BKG-TL-0006",
                leg(0, true, TRIP_OUT, null, null, null),
                leg(1, true, TRIP_BACK, SUPPLIER_BACK, null, null));
        when(transferRefs.snapshotsForRoute(any(), any())).thenReturn(List.of());

        List<Review> opened = open.execute("BKG-TL-0006", OWNER);

        assertThat(opened).hasSize(1);
        assertThat(opened.getFirst().legIndex()).isEqualTo(1);
        assertThat(reviews.count()).isEqualTo(1);
    }
}
