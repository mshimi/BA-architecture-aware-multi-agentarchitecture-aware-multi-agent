package com.example.demo.review.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.review.ReviewQueries;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.domain.TransferReview;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link ReviewQueries} over the subtype hierarchy: the stats count every submitted
 * review (consent and moderation gate display, never the numbers), only fully-gated reviews reach the
 * published list, and the customer/moderation lists are scoped and ordered.
 * {@code @Transactional} — rolls back, no residue.
 */
@SpringBootTest
@Transactional
class ReviewQueriesIntegrationTest {

    @Autowired
    private ReviewQueries queries;

    @Autowired
    private ReviewRepository reviews;

    @Autowired
    private EntityManager entityManager;

    private static final UUID EXCURSION = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();

    private ExcursionReview openExcursion(String reference, UUID owner) {
        return (ExcursionReview) reviews.save(ExcursionReview.open(reference, owner, EXCURSION,
                "sunset-cruise", null, SUPPLIER, List.of()));
    }

    @Test
    void statsCountEverySubmittedReviewRegardlessOfConsentOrModeration() {
        UUID owner = UUID.randomUUID();
        // submitted: 5 (no consent), 4 (consent + pending text), 3 (consent, rejected text) → avg 4.0
        Review five = openExcursion("BKG-QS-0001", owner);
        five.submit(Map.of(), 5, null, 5, null, false, false);
        reviews.save(five);
        Review four = openExcursion("BKG-QS-0002", owner);
        four.submit(Map.of(), 4, "pending text", 4, null, true, false);
        reviews.save(four);
        Review three = openExcursion("BKG-QS-0003", owner);
        three.submit(Map.of(), 3, "rejected text", 3, null, true, false);
        three.rejectText();
        reviews.save(three);
        // an OPEN review and a different excursion's review must not count
        openExcursion("BKG-QS-0004", owner);
        Review other = reviews.save(ExcursionReview.open("BKG-QS-0005", owner, UUID.randomUUID(),
                "other", null, SUPPLIER, List.of()));
        other.submit(Map.of(), 1, null, 1, null, false, false);
        reviews.save(other);
        entityManager.flush();

        ReviewQueries.ReviewStats stats = queries.statsForExcursion(EXCURSION);

        assertThat(stats.count()).isEqualTo(3);
        assertThat(stats.average()).isEqualTo(4.0);
    }

    @Test
    void supplierAndVehicleStatsSpanServiceKinds() {
        UUID owner = UUID.randomUUID();
        Review excursion = openExcursion("BKG-QS-0011", owner);
        excursion.submit(Map.of(), 5, null, 5, null, false, false);
        reviews.save(excursion);
        Review leg = reviews.save(TransferReview.open("BKG-QS-0012", 1, owner, UUID.randomUUID(),
                SUPPLIER, VEHICLE, List.of()));
        leg.submit(Map.of(), 3, null, 4, null, false, false);
        reviews.save(leg);
        entityManager.flush();

        assertThat(queries.statsForSupplier(SUPPLIER).count()).isEqualTo(2);
        assertThat(queries.statsForSupplier(SUPPLIER).average()).isEqualTo(4.0);
        assertThat(queries.statsForVehicle(VEHICLE).count()).isEqualTo(1);
        assertThat(queries.statsForVehicle(VEHICLE).average()).isEqualTo(3.0);
        assertThat(queries.websiteStats().count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void excursionAggregateCountsSeededAndGenuineReviewsTogether() {
        reviews.save(ExcursionReview.seed("SEED-SEO-001", UUID.randomUUID(), EXCURSION,
                "sunset-cruise", null, SUPPLIER, List.of(), Map.of(), 5, 5, java.time.Instant.now()));
        entityManager.flush();
        assertThat(queries.statsForExcursion(EXCURSION).count()).isEqualTo(1);
        assertThat(queries.statsForExcursion(EXCURSION).average()).isEqualTo(5.0);

        Review genuine = openExcursion("BKG-SEO-001", UUID.randomUUID());
        genuine.submit(Map.of(), 1, null, 1, null, false, false);
        reviews.save(genuine);
        entityManager.flush();
        assertThat(queries.statsForExcursion(EXCURSION).count()).isEqualTo(2);
        assertThat(queries.statsForExcursion(EXCURSION).average()).isEqualTo(3.0);
    }

    @Test
    void statsOnNothingAreZeroWithNullAverage() {
        ReviewQueries.ReviewStats stats = queries.statsForExcursion(UUID.randomUUID());

        assertThat(stats.count()).isZero();
        assertThat(stats.average()).isNull();
    }

    @Test
    void onlyFullyGatedReviewsArePublished() {
        UUID owner = UUID.randomUUID();
        // consented + published + no text → visible
        Review visible = openExcursion("BKG-QP-0001", owner);
        visible.submit(Map.of(), 5, null, 5, null, true, false);
        visible.publish();
        reviews.save(visible);
        // consented + published but text still pending → hidden
        Review pendingText = openExcursion("BKG-QP-0002", owner);
        pendingText.submit(Map.of(), 4, "waiting", 4, null, true, false);
        pendingText.publish();
        reviews.save(pendingText);
        // consented but not published by the admin → hidden
        Review unpublished = openExcursion("BKG-QP-0003", owner);
        unpublished.submit(Map.of(), 3, null, 3, null, true, false);
        reviews.save(unpublished);
        entityManager.flush();

        var published = queries.publishedReviews(10);

        assertThat(published).extracting(ReviewQueries.PublishedReview::id).containsExactly(visible.id());
    }

    @Test
    void excursionReviewPageAppliesTheFullGateAndPagesNewestFirst() {
        UUID owner = UUID.randomUUID();
        // visible: consented + published + approved text
        Review visible = openExcursion("BKG-QE-0001", owner);
        visible.submit(Map.of(), 5, "great trip", 5, null, true, false);
        visible.approveText(com.example.demo.language.Language.ENGLISH);
        visible.publish();
        reviews.save(visible);
        // visible: a second written one, so the page turns
        Review alsoVisible = openExcursion("BKG-QE-0005", owner);
        alsoVisible.submit(Map.of(), 4, "lovely crew", 4, null, true, false);
        alsoVisible.approveText(com.example.demo.language.Language.ENGLISH);
        alsoVisible.publish();
        reviews.save(alsoVisible);
        // NOT a card: consented + published but no text — a silent rating makes no card (it still counts in the
        // stats, asserted below), so it is absent from the page AND from its total (the contract of
        // publishedReviewsForExcursion: written reviews only)
        Review textless = openExcursion("BKG-QE-0002", owner);
        textless.submit(Map.of(), 4, null, 4, null, true, false);
        textless.publish();
        reviews.save(textless);
        // hidden: not consented — and a different excursion's published review must not leak in
        Review unconsented = openExcursion("BKG-QE-0003", owner);
        unconsented.submit(Map.of(), 1, "never mind", 1, null, false, false);
        reviews.save(unconsented);
        Review otherExcursion = reviews.save(ExcursionReview.open("BKG-QE-0004", owner, UUID.randomUUID(),
                "other-slug", null, SUPPLIER, List.of()));
        otherExcursion.submit(Map.of(), 5, "elsewhere", 5, null, true, false);
        otherExcursion.approveText(com.example.demo.language.Language.ENGLISH);
        otherExcursion.publish();
        reviews.save(otherExcursion);
        entityManager.flush();

        var pageOne = queries.publishedReviewsForExcursion("sunset-cruise", 0, 1);
        assertThat(pageOne.total()).isEqualTo(2);
        assertThat(pageOne.items()).hasSize(1);
        var pageTwo = queries.publishedReviewsForExcursion("sunset-cruise", 1, 1);
        assertThat(pageTwo.items()).hasSize(1);
        assertThat(pageOne.items().get(0).id()).isNotEqualTo(pageTwo.items().get(0).id());
        assertThat(List.of(pageOne.items().get(0).id(), pageTwo.items().get(0).id()))
                .containsExactlyInAnyOrder(visible.id(), alsoVisible.id());
        // the silent rating is not a card, but it IS a submission: the stats count all three of this owner's
        // consented-or-not submissions on the excursion (visible, alsoVisible, textless, unconsented)
        assertThat(queries.statsForExcursion(EXCURSION).count()).isEqualTo(4);
    }

    @Test
    void pointBreakdownAveragesEverySubmittedReviewRegardlessOfConsent() {
        UUID guide = UUID.randomUUID();
        UUID safety = UUID.randomUUID();
        List<ReviewPointSnapshot> points = List.of(
                new ReviewPointSnapshot(guide, "guide", new Translated<>(Map.of(Language.ENGLISH, "Guide")), null),
                new ReviewPointSnapshot(safety, "safety", new Translated<>(Map.of(Language.ENGLISH, "Safety")), null));
        UUID owner = UUID.randomUUID();
        Review first = reviews.save(ExcursionReview.open("BKG-QB-0001", owner, EXCURSION,
                "sunset-cruise", null, SUPPLIER, points));
        first.submit(Map.of(guide, 5, safety, 4), 5, null, 5, null, false, false); // no consent — still counts
        reviews.save(first);
        Review second = reviews.save(ExcursionReview.open("BKG-QB-0002", owner, EXCURSION,
                "sunset-cruise", null, SUPPLIER, points));
        second.submit(Map.of(guide, 4), 4, null, 4, null, true, false); // safety skipped — not counted for it
        reviews.save(second);
        entityManager.flush();

        var breakdown = queries.pointBreakdownForExcursion("sunset-cruise");

        assertThat(breakdown).hasSize(2);
        var byPoint = breakdown.stream().collect(
                java.util.stream.Collectors.toMap(ReviewQueries.PointAverage::pointId, b -> b));
        assertThat(byPoint.get(guide).average()).isEqualTo(4.5);
        assertThat(byPoint.get(guide).count()).isEqualTo(2);
        assertThat(byPoint.get(safety).average()).isEqualTo(4.0);
        assertThat(byPoint.get(safety).count()).isEqualTo(1);
        assertThat(queries.pointBreakdownForExcursion("never-reviewed")).isEmpty();
    }

    @Test
    void myReviewsAreOwnerScopedAndModerationInboxHoldsPendingTexts() {
        UUID owner = UUID.randomUUID();
        Review mineOpen = openExcursion("BKG-QM-0001", owner);
        Review mineSent = openExcursion("BKG-QM-0002", owner);
        mineSent.submit(Map.of(), 4, "please moderate me", 4, null, false, false);
        reviews.save(mineSent);
        openExcursion("BKG-QM-0003", UUID.randomUUID());
        entityManager.flush();

        var mine = queries.myReviews(owner);
        assertThat(mine).hasSize(2);
        assertThat(mine).filteredOn(ReviewQueries.MyReview::submitted).hasSize(1);
        assertThat(mine).filteredOn(r -> !r.submitted())
                .extracting(ReviewQueries.MyReview::id).containsExactly(mineOpen.id());

        var inbox = queries.moderationInbox(50);
        assertThat(inbox).extracting(ReviewQueries.ModerationItem::id).contains(mineSent.id());
        assertThat(inbox).allSatisfy(item ->
                assertThat(item.comment() != null || item.websiteComment() != null).isTrue());
    }
}
