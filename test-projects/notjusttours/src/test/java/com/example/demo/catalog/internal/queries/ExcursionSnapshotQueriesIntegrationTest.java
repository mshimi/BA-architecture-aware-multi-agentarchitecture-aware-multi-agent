package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.catalog.ExcursionSnapshotQueries;
import com.example.demo.language.Language;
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
 * The public {@link ExcursionSnapshotQueries} port against real seeded rows: a LIVE excursion yields the whole
 * display snapshot (content unwrapped from the domain jsonb shapes, classification resolved to names, the live
 * block), anything not currently live yields empty. Caches are cleared around each test — the excursionref name
 * lists are {@code @Cacheable} full-list caches, and rows seeded inside this transaction must neither miss a
 * stale cache nor leak into one.
 */
@SpringBootTest
@Transactional
class ExcursionSnapshotQueriesIntegrationTest {

    @Autowired
    DSLContext dsl;

    @Autowired
    ExcursionSnapshotQueries snapshots;

    @Autowired
    CacheManager cacheManager;

    private final UUID excursionId = UUID.randomUUID();
    private final UUID cityId = UUID.randomUUID();
    private final UUID coverImageId = UUID.randomUUID();
    private final UUID firstImage = UUID.randomUUID();
    private final UUID secondImage = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final UUID tagId = UUID.randomUUID();

    @BeforeEach
    @AfterEach
    void clearCaches() {
        cacheManager.getCacheNames().forEach(name ->
                Objects.requireNonNull(cacheManager.getCache(name)).clear());
    }

    private void seedLiveExcursion() {
        dsl.insertInto(table("excursion_categories"))
                .set(field("id"), categoryId)
                .set(field("name"), "{\"ENGLISH\":\"Boat trips\"}")
                .set(field("slug"), "boat-trips")
                .set(field("active"), true)
                .set(field("sort_order"), 0) // primitive int on CategoryView.Detail — null breaks the projection
                .execute();
        dsl.insertInto(table("excursion_tags"))
                .set(field("id"), tagId)
                .set(field("name"), "{\"ENGLISH\":\"family\"}") // converter JSON, like the category above
                .set(field("slug"), "family")
                .set(field("active"), true)
                .execute();
        dsl.insertInto(table("excursions"))
                .set(field("id"), excursionId)
                .set(field("version"), 0L)
                .set(field("slug"), "sunset-cruise")
                .set(field("type"), "SHARED")
                .set(field("status"), "PUBLISHED")
                .set(field("transfer_requirement"), "OPTIONAL")
                .set(field("cost_currency"), "EUR")
                .set(field("is_limited"), false)
                .set(field("supplier_id"), UUID.randomUUID())
                .set(field("city_id"), cityId)
                .set(field("cover_image_id"), coverImageId)
                .set(field("duration_minutes"), 240)
                .set(field("children_allowed"), true)
                .set(field("min_age"), 6)
                .set(field("min_pax"), 1)
                .set(field("content_title"),
                        JSON.valueOf("{\"text\": {\"ENGLISH\": {\"value\": \"Sunset Cruise\"}}}"))
                .set(field("content_short_description"),
                        JSON.valueOf("{\"text\": {\"ENGLISH\": {\"value\": \"A short pitch\"}}}"))
                .set(field("content_long_description"),
                        JSON.valueOf("{\"text\": {\"ENGLISH\": {\"value\": \"The long story\"}}}"))
                .set(field("content_meeting_point"), JSON.valueOf(
                        "{\"description\": {\"ENGLISH\": {\"value\": \"At the marina\"}},"
                                + " \"address\": {\"value\": \"Marina street 1\"}}"))
                .set(field("content_highlights"), JSON.valueOf(
                        "{\"items\": [{\"text\": {\"ENGLISH\": {\"value\": \"Dinner on board\"}}, \"order\": 0}]}"))
                .set(field("content_itinerary"), JSON.valueOf(
                        "{\"steps\": [{\"title\": {\"ENGLISH\": {\"value\": \"Board\"}},"
                                + " \"description\": {\"ENGLISH\": {\"value\": \"Meet at the pier\"}},"
                                + " \"order\": 0}]}"))
                .set(field("images"), JSON.valueOf(
                        "[{\"mediaId\": \"" + secondImage + "\", \"priority\": 1},"
                                + " {\"mediaId\": \"" + firstImage + "\", \"priority\": 0}]"))
                .set(field("category_ids"), JSON.valueOf("[\"" + categoryId + "\"]"))
                .set(field("tag_ids"), JSON.valueOf("[\"" + tagId + "\"]"))
                .execute();
        dsl.insertInto(table("live_excursions"))
                .set(field("id"), UUID.randomUUID())
                .set(field("excursion_id"), excursionId)
                .set(field("slug"), "sunset-cruise")
                .set(field("excursion_type"), "SHARED")
                .set(field("transfer_requirement"), "OPTIONAL")
                .set(field("state"), "LIVE")
                .set(field("live_at"), OffsetDateTime.parse("2026-06-15T08:30:00Z"))
                .set(field("from_price_currency"), "EUR")
                .set(field("from_price_amount"), new BigDecimal("49.00"))
                .set(field("from_price_offer_amount"), new BigDecimal("39.20"))
                .set(field("from_price_offer_kind"), "PERCENTAGE_DISCOUNT")
                .set(field("fake_booking_count"), 1200)
                .set(field("real_booking_count"), 3)
                .set(field("fake_review_count"), 240)
                .set(field("real_review_count"), 1)
                .set(field("fake_average_rating"), new BigDecimal("4.70"))
                .execute();
    }

    @Test
    void aLiveExcursionYieldsTheWholeDisplaySnapshot() {
        seedLiveExcursion();

        ExcursionSnapshotQueries.LiveExcursionSnapshot snapshot =
                snapshots.liveSnapshot(excursionId).orElseThrow();

        assertThat(snapshot.excursionId()).isEqualTo(excursionId);
        assertThat(snapshot.slug()).isEqualTo("sunset-cruise");
        assertThat(snapshot.title().get(Language.ENGLISH)).isEqualTo("Sunset Cruise");
        assertThat(snapshot.type()).isEqualTo(ExcursionCardQueries.ExcursionType.SHARED);
        assertThat(snapshot.coverImageId()).isEqualTo(coverImageId);
        assertThat(snapshot.imageIds()).containsExactly(firstImage, secondImage); // priority order
        assertThat(snapshot.shortDescription().get(Language.ENGLISH)).isEqualTo("A short pitch");
        assertThat(snapshot.longDescription().get(Language.ENGLISH)).isEqualTo("The long story");
        assertThat(snapshot.highlights()).hasSize(1);
        assertThat(snapshot.highlights().get(0).get(Language.ENGLISH)).isEqualTo("Dinner on board");
        assertThat(snapshot.itinerary()).hasSize(1);
        assertThat(snapshot.itinerary().get(0).title().get(Language.ENGLISH)).isEqualTo("Board");
        assertThat(snapshot.meetingPointDescription().get(Language.ENGLISH)).isEqualTo("At the marina");
        assertThat(snapshot.meetingPointAddress()).isEqualTo("Marina street 1");
        assertThat(snapshot.durationMinutes()).isEqualTo(240);
        assertThat(snapshot.childrenAllowed()).isTrue();
        assertThat(snapshot.minAge()).isEqualTo(6);
        assertThat(snapshot.cityId()).isEqualTo(cityId);
        assertThat(snapshot.categories()).hasSize(1);
        assertThat(snapshot.categories().get(0).get(Language.ENGLISH)).isEqualTo("Boat trips");
        assertThat(snapshot.tags()).containsExactly("family");

        ExcursionSnapshotQueries.Live live = snapshot.live();
        assertThat(live.fromPrice()).isEqualByComparingTo("49.00");
        assertThat(live.fromPriceAfterOffer()).isEqualByComparingTo("39.20");
        assertThat(live.offerKind()).isEqualTo(ExcursionSnapshotQueries.OfferKind.PERCENTAGE_DISCOUNT);
        assertThat(live.bookingCount()).isEqualTo(1203); // DISPLAYED = curated padding (1200) + earned (3)
        assertThat(live.reviewCount()).isEqualTo(240);
        assertThat(live.averageRating()).isEqualByComparingTo("4.70");
        assertThat(live.liveAt()).isEqualTo(OffsetDateTime.parse("2026-06-15T08:30:00Z").toInstant());
    }

    @Test
    void anythingNotCurrentlyLiveYieldsEmpty() {
        assertThat(snapshots.liveSnapshot(UUID.randomUUID())).isEmpty();
    }
}
