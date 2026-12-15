package com.example.demo.review.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.example.demo.language.Language;
import com.example.demo.review.ReviewedService;
import com.example.demo.review.internal.domain.Review.Status;
import com.example.demo.review.internal.domain.Review.TextModeration;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure-JVM tests for the {@link Review} hierarchy: the subtype subjects (excursion identity incl. slug and
 * live row; transfer legs with their own supplier/vehicle), the frozen point snapshots, the submit-once
 * guard, rating validation against the frozen points, the text-moderation derivation, and the
 * consent-gated publication rules.
 */
class ReviewTest {

    private static final UUID POINT_GUIDE = UUID.randomUUID();
    private static final UUID POINT_FOOD = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID EXCURSION = UUID.randomUUID();
    private static final UUID LIVE_ROW = UUID.randomUUID();
    private static final UUID TRIP = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();

    private static ReviewPointSnapshot point(UUID id, String slug) {
        return new ReviewPointSnapshot(id, slug, new Translated<>(Map.of(Language.ENGLISH, slug)), null);
    }

    private static ExcursionReview openExcursionReview() {
        return ExcursionReview.open("BKG-000001", OWNER, EXCURSION, "sunset-cruise", LIVE_ROW, SUPPLIER,
                List.of(point(POINT_GUIDE, "guide"), point(POINT_FOOD, "food")));
    }

    // ── opening ──────────────────────────────────────────────────────────────────

    @Test
    void anExcursionReviewFreezesItsSubjectAndPointsAndStartsOpen() {
        ExcursionReview review = openExcursionReview();

        assertThat(review.status()).isEqualTo(Status.OPEN);
        assertThat(review.serviceKind()).isEqualTo(ReviewedService.EXCURSION);
        assertThat(review.serviceId()).isEqualTo(EXCURSION);
        assertThat(review.excursionSlug()).isEqualTo("sunset-cruise");
        assertThat(review.liveExcursionId()).isEqualTo(LIVE_ROW);
        assertThat(review.legIndex()).isEqualTo(Review.EXCURSION_LEG);
        assertThat(review.reviewPointIds()).containsExactlyInAnyOrder(POINT_GUIDE, POINT_FOOD);
        assertThat(review.reviewPoints()).extracting(ReviewPointSnapshot::slug)
                .containsExactly("guide", "food");
        assertThat(review.pointRatings()).isEmpty();
        assertThat(review.consentToPublish()).isFalse();
        assertThat(review.adminPublished()).isFalse();
        assertThat(review.textModeration()).isNull();
        assertThat(review.createdAt()).isNotNull();
        assertThat(review.submittedAt()).isNull();
    }

    @Test
    void aTransferLegReviewCarriesItsOwnTripSupplierAndVehicle() {
        TransferReview returnLeg = TransferReview.open("BKG-000002", 1, OWNER, TRIP, SUPPLIER, VEHICLE,
                List.of(point(POINT_GUIDE, "driver")));

        assertThat(returnLeg.serviceKind()).isEqualTo(ReviewedService.TRANSFER);
        assertThat(returnLeg.serviceId()).isEqualTo(TRIP);
        assertThat(returnLeg.legIndex()).isEqualTo(1);
        assertThat(returnLeg.tripId()).isEqualTo(TRIP);
        assertThat(returnLeg.vehicleId()).isEqualTo(VEHICLE);
    }

    @Test
    void aNegativeLegIndexIsRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> TransferReview.open(
                "BKG-000002", -1, OWNER, TRIP, SUPPLIER, null, List.of()));
    }

    // ── submitting ───────────────────────────────────────────────────────────────

    @Test
    void submitStoresRatingsAndNeedsNoModerationWithoutText() {
        Review review = openExcursionReview();

        review.submit(Map.of(POINT_GUIDE, 5, POINT_FOOD, 4), 5, null, 4, "  ", false, false);

        assertThat(review.status()).isEqualTo(Status.SUBMITTED);
        assertThat(review.pointRatings()).containsEntry(POINT_GUIDE, 5).containsEntry(POINT_FOOD, 4);
        assertThat(review.overallRating()).isEqualTo(5);
        assertThat(review.platformRating()).isEqualTo(4);
        assertThat(review.comment()).isNull();
        assertThat(review.websiteComment()).isNull();
        assertThat(review.textModeration()).isEqualTo(TextModeration.NOT_NEEDED);
        assertThat(review.submittedAt()).isNotNull();
    }

    @Test
    void anyFreeTextPutsTheSubmissionIntoModeration() {
        Review withComment = openExcursionReview();
        withComment.submit(Map.of(), 4, "Great day out", 5, null, true, false);
        assertThat(withComment.textModeration()).isEqualTo(TextModeration.PENDING);

        Review withWebsiteComment = openExcursionReview();
        withWebsiteComment.submit(Map.of(), 4, null, 5, "Booking was easy", false, false);
        assertThat(withWebsiteComment.textModeration()).isEqualTo(TextModeration.PENDING);
    }

    @Test
    void pointsMayBeSkippedButNeverInvented() {
        Review skipping = openExcursionReview();
        skipping.submit(Map.of(POINT_GUIDE, 5), 5, null, 5, null, false, false);
        assertThat(skipping.pointRatings()).containsOnlyKeys(POINT_GUIDE);

        Review inventing = openExcursionReview();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> inventing.submit(Map.of(UUID.randomUUID(), 5), 5, null, 5, null, false, false))
                .withMessageContaining("unknown review point");
    }

    @Test
    void everyRatingMustBeOneToFive() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> openExcursionReview().submit(Map.of(), 0, null, 5, null, false, false));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> openExcursionReview().submit(Map.of(), 6, null, 5, null, false, false));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> openExcursionReview().submit(Map.of(), 5, null, 0, null, false, false));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> openExcursionReview().submit(Map.of(POINT_GUIDE, 6), 5, null, 5, null, false, false));
    }

    @Test
    void submitIsOnceOnly() {
        Review review = openExcursionReview();
        review.submit(Map.of(), 5, null, 5, null, false, false);

        assertThatIllegalStateException()
                .isThrownBy(() -> review.submit(Map.of(), 4, null, 4, null, false, false))
                .withMessageContaining("already been submitted");
    }

    // ── moderation ───────────────────────────────────────────────────────────────

    @Test
    void textlessReviewsCannotBeModerated() {
        Review open = openExcursionReview();
        assertThatIllegalStateException()
                .isThrownBy(() -> open.approveText(Language.ENGLISH));

        Review ratingsOnly = openExcursionReview();
        ratingsOnly.submit(Map.of(), 5, null, 5, null, false, false);
        assertThatIllegalStateException().isThrownBy(ratingsOnly::rejectText);
    }

    @Test
    void rejectedTextHidesTheReviewButKeepsTheRatings() {
        Review review = openExcursionReview();
        review.submit(Map.of(POINT_GUIDE, 5), 5, "meh", 5, null, true, false);
        review.publish();
        review.rejectText();

        assertThat(review.textModeration()).isEqualTo(TextModeration.REJECTED);
        assertThat(review.isPubliclyVisible()).isFalse();
        assertThat(review.overallRating()).isEqualTo(5);
        assertThat(review.pointRatings()).containsEntry(POINT_GUIDE, 5);
    }

    // ── publication ──────────────────────────────────────────────────────────────

    @Test
    void publishingIsRefusedWithoutConsentOrBeforeSubmit() {
        Review open = openExcursionReview();
        assertThatIllegalStateException().isThrownBy(open::publish);

        Review noConsent = openExcursionReview();
        noConsent.submit(Map.of(), 5, null, 5, null, false, false);
        assertThatIllegalStateException()
                .isThrownBy(noConsent::publish)
                .withMessageContaining("did not consent");
    }

    @Test
    void visibilityNeedsConsentPublicationAndClearedText() {
        Review review = openExcursionReview();
        review.submit(Map.of(), 5, "lovely trip", 5, null, true, false);
        assertThat(review.isPubliclyVisible()).isFalse();

        review.publish();
        assertThat(review.isPubliclyVisible()).as("text still pending").isFalse();

        review.approveText(Language.ENGLISH);
        assertThat(review.isPubliclyVisible()).isTrue();

        review.hide();
        assertThat(review.isPubliclyVisible()).isFalse();
    }

    @Test
    void aRatingsOnlyConsentedReviewIsVisibleOncePublished() {
        Review review = openExcursionReview();
        review.submit(Map.of(POINT_GUIDE, 4), 4, null, 5, null, true, false);
        review.publish();

        assertThat(review.isPubliclyVisible()).isTrue();
    }

    // ── the name consent and the text language ───────────────────────────────────

    @Test
    void submitStoresTheNameConsentAndAnUnaskedRowReadsNo() {
        Review consenting = openExcursionReview();
        consenting.submit(Map.of(), 5, null, 5, null, true, true);
        assertThat(consenting.showName()).isTrue();

        Review declining = openExcursionReview();
        declining.submit(Map.of(), 5, null, 5, null, true, false);
        assertThat(declining.showName()).isFalse();

        // A row that predates the question — nobody consented to something they were never asked.
        assertThat(openExcursionReview().showName()).isFalse();
    }

    @Test
    void approvingTextNamesItsLanguageAndRefusesNone() {
        Review review = openExcursionReview();
        review.submit(Map.of(), 5, "Wunderbarer Tag", 5, null, true, false);

        assertThat(review.textLanguage()).as("unjudged until approval").isNull();
        review.approveText(Language.GERMAN);
        assertThat(review.textModeration()).isEqualTo(TextModeration.APPROVED);
        assertThat(review.textLanguage()).isEqualTo(Language.GERMAN);

        Review unjudged = openExcursionReview();
        unjudged.submit(Map.of(), 5, "some text", 5, null, true, false);
        org.assertj.core.api.Assertions.assertThatNullPointerException()
                .isThrownBy(() -> unjudged.approveText(null));
        assertThat(unjudged.textModeration()).isEqualTo(TextModeration.PENDING);
    }
}
