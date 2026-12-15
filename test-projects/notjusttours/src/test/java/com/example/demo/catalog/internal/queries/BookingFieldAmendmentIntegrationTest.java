package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

import com.example.demo.catalog.ExcursionSnapshotQueries;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetBookingFieldAmendmentUseCase;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.annotation.Transactional;

/**
 * The booking-field amendment rule end to end on the catalog side: a row that predates it reads as the platform
 * default, the use case changes it, and the change reaches the public snapshot port other modules freeze from.
 */
@SpringBootTest
@Transactional
class BookingFieldAmendmentIntegrationTest {

    @Autowired
    DSLContext dsl;

    @Autowired
    ExcursionSnapshotQueries snapshots;

    @Autowired
    SetBookingFieldAmendmentUseCase setAmendment;

    @Autowired
    CacheManager cacheManager;

    @Autowired
    EntityManager em;

    private final UUID excursionId = UUID.randomUUID();

    @BeforeEach
    @AfterEach
    void clearCaches() {
        cacheManager.getCacheNames().forEach(name ->
                Objects.requireNonNull(cacheManager.getCache(name)).clear());
    }

    /** Seeded without {@code booking_field_amendment} — the shape of a row written before V22. */
    @BeforeEach
    void seedLiveExcursion() {
        dsl.insertInto(table("excursions"))
                .set(field("id"), excursionId)
                .set(field("version"), 0L)
                .set(field("slug"), "amendment-cruise")
                .set(field("type"), "SHARED")
                // DRAFT with no media: the publish audit is only allowed on a PUBLISHED row, and an aggregate
                // with no media cannot compute readiness — which the domain never has to, since an excursion
                // without media never reaches PUBLISHED. The port keys off the live projection below, not this
                // status, so the excursion still resolves as live.
                .set(field("status"), "DRAFT")
                .set(field("transfer_requirement"), "OPTIONAL")
                .set(field("cost_currency"), "EUR")
                .set(field("is_limited"), false)
                .set(field("supplier_id"), UUID.randomUUID())
                .set(field("min_pax"), 1)
                .set(field("content_title"), JSON.valueOf("{\"text\": {\"ENGLISH\": {\"value\": \"Cruise\"}}}"))
                // The classification columns as the builder writes them — empty, not absent. Hibernate maps an
                // embeddable whose every component is null to a null ExcursionRefAssignments, which no real row
                // produces; the amendment column is deliberately left out, that being the point of the test.
                .set(field("category_ids"), JSON.valueOf("[]"))
                .set(field("tag_ids"), JSON.valueOf("[]"))
                .set(field("info_item_ids"), JSON.valueOf("[]"))
                .set(field("review_point_ids"), JSON.valueOf("[]"))
                .set(field("booking_fields"), JSON.valueOf("[]"))
                .execute();
        dsl.insertInto(table("live_excursions"))
                .set(field("id"), UUID.randomUUID())
                .set(field("excursion_id"), excursionId)
                .set(field("slug"), "amendment-cruise")
                .set(field("excursion_type"), "SHARED")
                .set(field("transfer_requirement"), "OPTIONAL")
                .set(field("state"), "LIVE")
                .set(field("live_at"), OffsetDateTime.parse("2026-06-15T08:30:00Z"))
                .set(field("from_price_currency"), "EUR")
                .set(field("from_price_amount"), new BigDecimal("49.00"))
                .set(field("fake_booking_count"), 10)
                .set(field("real_booking_count"), 1)
                .set(field("fake_review_count"), 2)
                .set(field("real_review_count"), 0)
                .execute();
    }

    @Test
    void anExcursionWithoutTheRuleReadsAsThePlatformDefault() {
        ExcursionSnapshotQueries.BookingFieldAmendment rule =
                snapshots.liveSnapshot(excursionId).orElseThrow().bookingFieldAmendment();

        assertThat(rule.policy()).isEqualTo(ExcursionSnapshotQueries.AmendmentPolicy.ALLOWED);
        assertThat(rule.hoursBeforeStart()).isEqualTo(24);
    }

    @Test
    void theUseCaseChangesItAndThePortSeesIt() {
        setAmendment.execute(new SetBookingFieldAmendmentUseCase.Command(excursionId, null,
                new BookingFieldAmendment(BookingFieldAmendment.Policy.DENIED, 72)));
        // The write is JPA and the read is jOOQ: inside one transaction the change only reaches the database
        // when the persistence context is flushed, which a commit would normally do.
        em.flush();

        ExcursionSnapshotQueries.BookingFieldAmendment rule =
                snapshots.liveSnapshot(excursionId).orElseThrow().bookingFieldAmendment();

        assertThat(rule.policy()).isEqualTo(ExcursionSnapshotQueries.AmendmentPolicy.DENIED);
        assertThat(rule.hoursBeforeStart()).isEqualTo(72);
    }

    @Test
    void aForeignSupplierCannotChangeIt() {
        var failure = setAmendment.execute(new SetBookingFieldAmendmentUseCase.Command(
                excursionId, UUID.randomUUID(), BookingFieldAmendment.defaults()));

        assertThat(failure.isSuccess()).isFalse();
    }
}
