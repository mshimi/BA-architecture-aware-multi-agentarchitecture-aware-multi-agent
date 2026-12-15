package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.catalog.internal.queries.views.DestinationCount;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executes {@link LiveExcursionQueries#getBySlug} (backed by the jOOQ {@link LiveExcursionViewJooqRepository})
 * against a real PostgreSQL (Testcontainers): a saved excursion + its live projection are read back as a single
 * {@link LiveExcursionDetail} — proving the {@code live_excursions ⋈ excursions} join maps <em>both</em> the whole
 * {@link com.example.demo.catalog.internal.queries.views.ExcursionRow} and the live projection, that the
 * {@code state = LIVE} filter hides removed rows, and — deliberately seeding a mismatched transfer requirement —
 * that the per-table {@code into(...)} split keeps each table's copy of a duplicated column name apart.
 */
@SpringBootTest
class LiveExcursionQueriesIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    LiveExcursionRepository liveRepository;

    @Autowired
    LiveExcursionQueries queries;

    @Test
    @Transactional
    void getBySlugReturnsTheWholeExcursionRowPlusItsLiveProjection() {
        UUID excursionId = persistExcursion(TransferRequirement.OPTIONAL);
        String slug = slugOf(excursionId);

        // The live row deliberately carries a DIFFERENT transfer requirement (REQUIRED) than the excursion
        // (OPTIONAL) so the assertions below prove the join-split reads each table's own transfer_requirement column.
        LiveExcursion live = LiveExcursion.create(excursionId, slug, ExcursionType.SHARED,
                TransferRequirement.REQUIRED, ConfirmationMode.INSTANT,
                FromPrice.withOffer(new BigDecimal("100.00"), new BigDecimal("80.00"),
                        OfferKind.PERCENTAGE_DISCOUNT, Currency.EUR),
                new BigDecimal("80.00"), List.of(), SocialProof.none());
        liveRepository.save(live);
        em.flush();
        em.clear();

        Optional<LiveExcursionDetail> found = queries.getBySlug(slug);
        assertThat(found).isPresent();
        LiveExcursionDetail detail = found.get();

        // The whole excursion row came through (excursion-only fields prove the excursions mapping).
        assertThat(detail.excursion().id()).isEqualTo(excursionId);
        assertThat(detail.excursion().slug()).isEqualTo(slug);
        assertThat(detail.excursion().title().get(Language.ENGLISH)).isEqualTo("Sunset Felucca Cruise");
        assertThat(detail.excursion().shortDescription().get(Language.ENGLISH)).isEqualTo("A calm evening sail.");
        assertThat(detail.excursion().minPax()).isEqualTo(2);

        // The live projection came through (live-only fields prove the live_excursions mapping).
        assertThat(detail.live().excursionId()).isEqualTo(excursionId);
        assertThat(detail.live().slug()).isEqualTo(slug);
        assertThat(detail.live().state()).isEqualTo(State.LIVE);
        assertThat(detail.live().fromPriceAmount()).isEqualByComparingTo("100.00");
        assertThat(detail.live().fromPriceOfferAmount()).isEqualByComparingTo("80.00");
        assertThat(detail.live().fromPriceOfferKind()).isEqualTo(OfferKind.PERCENTAGE_DISCOUNT);

        // The into(...) split resolves each table's OWN copy of the duplicated transfer_requirement column.
        assertThat(detail.excursion().transferRequirement()).isEqualTo(TransferRequirement.OPTIONAL);
        assertThat(detail.live().transferRequirement()).isEqualTo(TransferRequirement.REQUIRED);
    }

    @Test
    @Transactional
    void getBySlugIgnoresRemovedRows() {
        UUID excursionId = persistExcursion(TransferRequirement.OPTIONAL);
        String slug = slugOf(excursionId);

        LiveExcursion live = LiveExcursion.create(excursionId, slug, ExcursionType.SHARED,
                TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR),
                new BigDecimal("100.00"), List.of(), SocialProof.none());
        live.takeOffSale(); // REMOVED — must not be returned by the storefront read
        liveRepository.save(live);
        em.flush();
        em.clear();

        assertThat(queries.getBySlug(slug)).isEmpty();
    }

    @Test
    @Transactional
    void upcomingDepartureRequiresANonPastProjectedDate() {
        UUID id = persistExcursion(TransferRequirement.OPTIONAL);
        LiveExcursion live = LiveExcursion.create(id, slugOf(id), ExcursionType.SHARED,
                TransferRequirement.OPTIONAL, ConfirmationMode.ON_REQUEST,
                FromPrice.of(new BigDecimal("50.00"), Currency.EUR), new BigDecimal("50.00"),
                List.of("2099-12-31"), SocialProof.none());
        liveRepository.save(live);
        em.flush();
        assertThat(queries.getBySlug(slugOf(id)).orElseThrow().live().hasUpcomingDeparture()).isTrue();

        em.createNativeQuery("update live_excursions set sellable_dates = '[\"2000-01-01\"]'::jsonb")
                .executeUpdate();
        em.clear();
        assertThat(queries.getBySlug(slugOf(id)).orElseThrow().live().hasUpcomingDeparture()).isFalse();

        em.createNativeQuery("update live_excursions set sellable_dates = '[]'::jsonb").executeUpdate();
        assertThat(queries.getBySlug(slugOf(id)).orElseThrow().live().hasUpcomingDeparture()).isFalse();
    }

    @Test
    void getBySlugReturnsEmptyForAnUnknownSlug() {
        assertThat(queries.getBySlug("no-such-slug")).isEmpty();
    }

    @Test
    @Transactional
    void destinationsCountLiveExcursionsPerCityMostFirstExcludingRemovedAndCityless() {
        UUID cityA = UUID.randomUUID();
        UUID cityB = UUID.randomUUID();
        UUID cityRemovedOnly = UUID.randomUUID();

        liveExcursionInCity(cityA, State.LIVE);
        liveExcursionInCity(cityA, State.LIVE);            // cityA has 2 live
        liveExcursionInCity(cityB, State.LIVE);            // cityB has 1 live
        liveExcursionInCity(cityRemovedOnly, State.REMOVED); // removed row → not a destination
        liveExcursionInCity(null, State.LIVE);             // live but no city → excluded
        em.flush();
        em.clear();

        List<DestinationCount> destinations = queries.destinations(50);

        Map<UUID, Integer> countByCity = destinations.stream()
                .collect(Collectors.toMap(DestinationCount::cityId, DestinationCount::excursionCount));
        assertThat(countByCity)
                .containsEntry(cityA, 2)
                .containsEntry(cityB, 1)
                .doesNotContainKey(cityRemovedOnly); // a REMOVED-only city is not a destination

        // Most-live-first: cityA (2) ranks before cityB (1).
        List<UUID> mineRanked = destinations.stream()
                .map(DestinationCount::cityId)
                .filter(Set.of(cityA, cityB)::contains)
                .toList();
        assertThat(mineRanked).containsExactly(cityA, cityB);
    }

    @Test
    @Transactional
    void sitemapIncludesEveryLiveSlugInOrderWithoutRemovedRowsOrDrafts() {
        for (int i = 0; i < 45; i++) {
            liveExcursionInCity(UUID.randomUUID(), State.LIVE);
        }
        liveExcursionInCity(UUID.randomUUID(), State.REMOVED);
        Excursion draft = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Unpublished draft")),
                        ExcursionType.SHARED, TransferRequirement.UNAVAILABLE,
                        SupplierInfo.of(UUID.randomUUID()), Currency.EUR)
                .paxRange(new PaxRange(1, 8)).build();
        em.persist(draft);
        em.flush();
        em.createNativeQuery("update excursions set updated_at = '2026-09-01T12:00:00Z'")
                .executeUpdate();
        em.clear();

        var sitemap = queries.sitemapExcursions();
        assertThat(sitemap).hasSize(45);
        assertThat(sitemap).extracting(item -> item.slug()).isSorted().doesNotHaveDuplicates();
        assertThat(sitemap).allSatisfy(item -> {
            assertThat(item.lastModified()).isEqualTo(java.time.Instant.parse("2026-09-01T12:00:00Z"));
            // no approvals yet: every entry is ready in implied English only (SEO batch 3)
            assertThat(item.locales()).containsExactly("en");
            assertThat(queries.getBySlug(item.slug())).isPresent();
        });
    }

    @Test
    @Transactional
    void readyLocalesFollowApprovalIntersectedWithStructuralCompleteness() {
        UUID id = persistExcursion(TransferRequirement.OPTIONAL);
        liveRepository.save(LiveExcursion.create(id, slugOf(id), ExcursionType.SHARED,
                TransferRequirement.OPTIONAL, ConfirmationMode.ON_REQUEST,
                FromPrice.of(new BigDecimal("50.00"), Currency.EUR), new BigDecimal("50.00"),
                List.of("2099-12-31"), SocialProof.none()));
        em.flush();
        // complete in EN+DE; approved DE (valid) + RU (translation broken since) — RU must be demoted
        em.createNativeQuery("update excursions set content_languages = '[\"ENGLISH\",\"GERMAN\"]'::jsonb,"
                        + " approved_locales = '[\"GERMAN\",\"RUSSIAN\"]'::jsonb where id = :id")
                .setParameter("id", id).executeUpdate();
        em.clear();

        assertThat(queries.sitemapExcursions()).singleElement()
                .satisfies(item -> assertThat(item.locales()).containsExactly("en", "de"));
        assertThat(queries.getBySlug(slugOf(id)).orElseThrow().excursion().readyLocaleCodes())
                .containsExactly("en", "de");
    }

    @Test
    @Transactional
    void directoryRetainsEmptyCitiesWithoutCountingRemovedHistoryOrDrafts() {
        UUID activeCity = UUID.randomUUID();
        UUID emptyCity = UUID.randomUUID();
        UUID draftCity = UUID.randomUUID();
        liveExcursionInCity(activeCity, State.LIVE);
        liveExcursionInCity(activeCity, State.REMOVED);
        liveExcursionInCity(activeCity, State.REMOVED);
        liveExcursionInCity(emptyCity, State.REMOVED);
        liveExcursionInCity(null, State.LIVE);
        Excursion draft = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Draft destination")),
                        ExcursionType.SHARED, TransferRequirement.UNAVAILABLE,
                        SupplierInfo.of(UUID.randomUUID()), Currency.EUR)
                .paxRange(new PaxRange(1, 8)).build();
        draft.setCity(draftCity);
        em.persist(draft);
        em.flush();
        em.clear();

        Map<UUID, Integer> counts = queries.destinationDirectory().stream()
                .collect(Collectors.toMap(DestinationCount::cityId, DestinationCount::excursionCount));
        assertThat(counts).hasSize(2).containsEntry(activeCity, 1).containsEntry(emptyCity, 0)
                .doesNotContainKey(draftCity);
        assertThat(queries.destinations(24)).extracting(DestinationCount::cityId)
                .doesNotContain(emptyCity, draftCity);
    }

    /** Persist an excursion (optionally in {@code cityId}) plus a live-projection row in the given state. */
    private void liveExcursionInCity(UUID cityId, State state) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Tour " + UUID.randomUUID())),
                        ExcursionType.SHARED, TransferRequirement.UNAVAILABLE, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .paxRange(new PaxRange(1, 8))
                .build();
        if (cityId != null) {
            excursion.setCity(cityId);
        }
        em.persist(excursion);
        em.flush(); // insert the excursion first so the live row's excursion_id FK resolves

        LiveExcursion live = LiveExcursion.create(excursion.id(), excursion.slug(), ExcursionType.SHARED,
                TransferRequirement.UNAVAILABLE, ConfirmationMode.INSTANT,
                FromPrice.of(new BigDecimal("50.00"), Currency.EUR),
                new BigDecimal("50.00"), List.of(), SocialProof.none());
        if (state == State.REMOVED) {
            live.takeOffSale();
        }
        liveRepository.save(live);
    }

    private UUID persistExcursion(TransferRequirement transferRequirement) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED, transferRequirement, SupplierInfo.of(UUID.randomUUID()), Currency.EUR)
                .shortDescription(new Translated<>(Map.of(Language.ENGLISH, "A calm evening sail.")))
                .paxRange(new PaxRange(2, 8))
                .build();
        em.persist(excursion);
        em.flush();
        return em.createQuery("select e.id from Excursion e", UUID.class).getSingleResult();
    }

    private String slugOf(UUID excursionId) {
        return em.createQuery("select e.slug.value from Excursion e where e.id = :id", String.class)
                .setParameter("id", excursionId)
                .getSingleResult();
    }
}
