package com.example.demo.review.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.language.Language;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.Review.Status;
import com.example.demo.review.internal.domain.Review.TextModeration;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.domain.TransferReview;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Round-trip tests for the {@link Review} single-table hierarchy: each subtype reloads as itself with its
 * subject columns, the JSON columns come back as what the domain put in — the {@link ReviewPointSnapshot}
 * list including its {@code Translated} label, and the {@code Map<UUID, Integer>} ratings with UUID keys —
 * and the {@code (booking_reference, leg_index)} unique pair holds (the registration idempotency guard).
 * {@code @Transactional} — every test rolls back, no committed rows leak into other suites.
 */
@SpringBootTest
@Transactional
class ReviewPersistenceIntegrationTest {

    @Autowired
    private ReviewRepository reviews;

    @Autowired
    private EntityManager entityManager;

    private static final UUID POINT_GUIDE = UUID.randomUUID();
    private static final UUID POINT_FOOD = UUID.randomUUID();

    private static ReviewPointSnapshot point(UUID id, String slug, String english, String german) {
        return new ReviewPointSnapshot(id, slug,
                new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german)), "icon-" + slug);
    }

    private Review reloaded(Review saved) {
        entityManager.flush();
        entityManager.clear();
        return reviews.findByBookingReferenceAndLegIndex(saved.bookingReference(), saved.legIndex()).orElseThrow();
    }

    @Test
    void anExcursionReviewRoundTripsWithItsSubjectAndSnapshotContent() {
        UUID owner = UUID.randomUUID();
        UUID excursion = UUID.randomUUID();
        UUID liveRow = UUID.randomUUID();
        UUID supplier = UUID.randomUUID();
        Review saved = reviews.save(ExcursionReview.open("BKG-RT-0001", owner, excursion, "sunset-cruise",
                liveRow, supplier, List.of(point(POINT_GUIDE, "guide", "Guide", "Reiseleiter"))));

        Review loaded = reloaded(saved);

        assertThat(loaded).isInstanceOf(ExcursionReview.class);
        ExcursionReview excursionReview = (ExcursionReview) loaded;
        assertThat(excursionReview.excursionId()).isEqualTo(excursion);
        assertThat(excursionReview.excursionSlug()).isEqualTo("sunset-cruise");
        assertThat(excursionReview.liveExcursionId()).isEqualTo(liveRow);
        assertThat(loaded.status()).isEqualTo(Status.OPEN);
        assertThat(loaded.ownerId()).isEqualTo(owner);
        assertThat(loaded.supplierId()).isEqualTo(supplier);
        assertThat(loaded.reviewPoints()).hasSize(1);
        ReviewPointSnapshot snapshot = loaded.reviewPoints().get(0);
        assertThat(snapshot.pointId()).isEqualTo(POINT_GUIDE);
        assertThat(snapshot.slug()).isEqualTo("guide");
        assertThat(snapshot.label().get(Language.GERMAN)).isEqualTo("Reiseleiter");
        assertThat(snapshot.iconKey()).isEqualTo("icon-guide");
        assertThat(loaded.textModeration()).isNull();
    }

    @Test
    void aSubmittedTransferLegReviewRoundTripsRatingsWithUuidKeys() {
        UUID trip = UUID.randomUUID();
        Review saved = reviews.save(TransferReview.open("BKG-RT-0002", 1, UUID.randomUUID(), trip,
                UUID.randomUUID(), null,
                List.of(point(POINT_GUIDE, "driver", "Driver", "Fahrer"),
                        point(POINT_FOOD, "punctuality", "Punctuality", "Pünktlichkeit"))));
        saved.submit(Map.of(POINT_GUIDE, 5, POINT_FOOD, 3), 4, "great driver", 5, null, true, false);
        reviews.save(saved);

        Review loaded = reloaded(saved);

        assertThat(loaded).isInstanceOf(TransferReview.class);
        assertThat(((TransferReview) loaded).tripId()).isEqualTo(trip);
        assertThat(loaded.status()).isEqualTo(Status.SUBMITTED);
        assertThat(loaded.pointRatings())
                .containsEntry(POINT_GUIDE, 5)
                .containsEntry(POINT_FOOD, 3);
        assertThat(loaded.overallRating()).isEqualTo(4);
        assertThat(loaded.platformRating()).isEqualTo(5);
        assertThat(loaded.comment()).isEqualTo("great driver");
        assertThat(loaded.consentToPublish()).isTrue();
        assertThat(loaded.textModeration()).isEqualTo(TextModeration.PENDING);
        assertThat(loaded.submittedAt()).isNotNull();
    }

    @Test
    void theBookingLegPairIsUnique() {
        UUID supplier = UUID.randomUUID();
        reviews.save(TransferReview.open("BKG-RT-0003", 0, UUID.randomUUID(), UUID.randomUUID(),
                supplier, null, List.of()));
        entityManager.flush();

        reviews.save(TransferReview.open("BKG-RT-0003", 0, UUID.randomUUID(), UUID.randomUUID(),
                supplier, null, List.of()));

        // a raw EntityManager flush bypasses Spring's exception translation, so Hibernate's type surfaces
        assertThatExceptionOfType(ConstraintViolationException.class)
                .isThrownBy(() -> entityManager.flush())
                .withMessageContaining("uq_reviews_booking_leg");
    }
}
