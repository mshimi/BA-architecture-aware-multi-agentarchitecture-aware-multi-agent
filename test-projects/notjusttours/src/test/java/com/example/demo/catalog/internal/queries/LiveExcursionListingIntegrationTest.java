package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSort;
import com.example.demo.catalog.internal.queries.inputs.LocationContext;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executes the filtered / sorted / paged {@link LiveExcursionQueries#getPaginated} listing (backed by the jOOQ
 * {@link LiveExcursionViewJooqRepository}) against a real PostgreSQL (Testcontainers). Seeds a small catalog of live
 * excursions and asserts every filter (including the {@code jsonb} array predicates — title, guide/content
 * languages, categories, area transfers), the sort orders, and paging with a total count. Only {@link State#LIVE}
 * rows are returned.
 */
@SpringBootTest
class LiveExcursionListingIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    LiveExcursionRepository liveRepository;

    @Autowired
    LiveExcursionQueries queries;

    @Test
    @Transactional
    void listsOnlyLiveDetailsAndExcludesRemoved() {
        UUID live = seed("Live One", ExcursionType.SHARED, TransferRequirement.OPTIONAL, Set.of(Language.ENGLISH),
                Set.of(UUID.randomUUID()), UUID.randomUUID(), UUID.randomUUID(), List.of(), true,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR), SocialProof.none());
        UUID removed = seedRemoved();

        Page<LiveExcursionDetail> page = list(LiveExcursionSearch.empty());

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(excursionIds(page)).containsExactly(live).doesNotContain(removed);
        LiveExcursionDetail detail = page.getContent().get(0);
        assertThat(detail.excursion().title().get(Language.ENGLISH)).isEqualTo("Live One"); // whole excursion row
        assertThat(detail.live().state()).isEqualTo(State.LIVE);                            // live projection
        assertThat(detail.live().fromPriceAmount()).isEqualByComparingTo("100.00");
    }

    @Test
    @Transactional
    void filtersByTitleAcrossAnyLanguageAndScopedToOne() {
        Catalog c = seedCatalog();

        assertThat(excursionIds(list(LiveExcursionSearch.builder().title("felucca").build())))
                .containsExactly(c.a);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().title("safari").build())))
                .containsExactly(c.c);
        // scoped to a language: "sunset" is in the English title (only) of A
        assertThat(excursionIds(list(LiveExcursionSearch.builder().title("sunset", Language.ENGLISH).build())))
                .containsExactly(c.a);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().title("sunset", Language.GERMAN).build())))
                .isEmpty();
    }

    @Test
    @Transactional
    void filtersByGuideLanguagesCategoriesAndContentLanguage() {
        Catalog c = seedCatalog();

        // guide languages — any-of overlap
        assertThat(excursionIds(list(LiveExcursionSearch.builder().guideLanguages(Set.of(Language.FRENCH)).build())))
                .containsExactly(c.b);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().guideLanguages(Set.of(Language.ENGLISH)).build())))
                .containsExactlyInAnyOrder(c.a, c.c);
        assertThat(excursionIds(list(LiveExcursionSearch.builder()
                .guideLanguages(Set.of(Language.GERMAN, Language.FRENCH)).build())))
                .containsExactlyInAnyOrder(c.a, c.b);

        // categories — any-of overlap
        assertThat(excursionIds(list(LiveExcursionSearch.builder().categoryIds(Set.of(c.catA)).build())))
                .containsExactlyInAnyOrder(c.a, c.c);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().categoryIds(Set.of(c.catC)).build())))
                .containsExactly(c.c);

        // content language — single value must be present (all seeded content is English)
        assertThat(excursionIds(list(LiveExcursionSearch.builder().contentLanguage(Language.ENGLISH).build())))
                .containsExactlyInAnyOrder(c.a, c.b, c.c);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().contentLanguage(Language.FRENCH).build())))
                .isEmpty();
    }

    @Test
    @Transactional
    void filtersByTransferOfferedAndByAreaOrUnavailable() {
        Catalog c = seedCatalog();

        // offered = OPTIONAL/REQUIRED (A, C); not offered = UNAVAILABLE (B)
        assertThat(excursionIds(list(LiveExcursionSearch.builder().offersTransfer(true).build())))
                .containsExactlyInAnyOrder(c.a, c.c);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().offersTransfer(false).build())))
                .containsExactly(c.b);

        // an area transfer for the area — OR transfer unavailable (B is always included as it needs none)
        assertThat(excursionIds(list(LiveExcursionSearch.builder().transferAreaIds(Set.of(c.areaHurghada)).build())))
                .containsExactlyInAnyOrder(c.a, c.b);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().transferAreaIds(Set.of(c.areaSharm)).build())))
                .containsExactlyInAnyOrder(c.c, c.b);
    }

    @Test
    @Transactional
    void filtersByCityTypeSupplierAndChildren() {
        Catalog c = seedCatalog();

        assertThat(excursionIds(list(LiveExcursionSearch.builder().cityId(c.cityCairo).build())))
                .containsExactlyInAnyOrder(c.a, c.c);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().type(ExcursionType.PRIVATE).build())))
                .containsExactly(c.b);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().supplierId(c.supX).build())))
                .containsExactlyInAnyOrder(c.a, c.c);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().childrenAllowed(false).build())))
                .containsExactly(c.b);
    }

    @Test
    @Transactional
    void filtersByPriceRangeAndOffer() {
        Catalog c = seedCatalog();
        // effective from-prices: A = 80 (after offer), B = 200, C = 50

        assertThat(excursionIds(list(LiveExcursionSearch.builder()
                .priceRange(LiveExcursionSearch.PriceRange.of(new BigDecimal("60"), new BigDecimal("150"))).build())))
                .containsExactly(c.a);
        assertThat(excursionIds(list(LiveExcursionSearch.builder()
                .priceRange(LiveExcursionSearch.PriceRange.atMost(new BigDecimal("60"))).build())))
                .containsExactly(c.c);
        assertThat(excursionIds(list(LiveExcursionSearch.builder()
                .priceRange(LiveExcursionSearch.PriceRange.atLeast(new BigDecimal("150"))).build())))
                .containsExactly(c.b);

        // has offer: only A carries a discounted price
        assertThat(excursionIds(list(LiveExcursionSearch.builder().hasOffer(true).build())))
                .containsExactly(c.a);
        assertThat(excursionIds(list(LiveExcursionSearch.builder().hasOffer(false).build())))
                .containsExactlyInAnyOrder(c.b, c.c);
    }

    @Test
    @Transactional
    void sortsByEffectivePriceAndPopularity() {
        Catalog c = seedCatalog();

        assertThat(excursionIds(sorted(LiveExcursionSort.builder().priceLowToHigh().build())))
                .containsExactly(c.c, c.a, c.b);   // 50, 80, 200
        assertThat(excursionIds(sorted(LiveExcursionSort.builder().priceHighToLow().build())))
                .containsExactly(c.b, c.a, c.c);   // 200, 80, 50
        assertThat(excursionIds(sorted(LiveExcursionSort.builder().bookingCount().build())))
                .containsExactly(c.b, c.a, c.c);   // 200, 50, 10
        assertThat(excursionIds(sorted(LiveExcursionSort.builder().rating().build())))
                .containsExactly(c.c, c.a, c.b);   // 5.00, 4.50, 3.00
    }

    /**
     * The exact-set lookup the wishlist runs. Unlike every other criterion this one does not narrow a browse —
     * the caller already holds the slugs (a visitor's likes) and is asking which of them are still live.
     */
    @Test
    @Transactional
    void filtersBySlugsAndSilentlyDropsOnesThatAreNotLive() {
        Catalog c = seedCatalog();
        UUID removed = seedRemoved();

        Page<LiveExcursionDetail> page = list(LiveExcursionSearch.builder()
                .slugs(Set.of(slugOf(c.a), slugOf(c.c), slugOf(removed)))
                .build());

        // The removed one is asked for and simply does not come back — that is what lets the wishlist hide a
        // like whose excursion has been unpublished without the caller checking anything.
        assertThat(excursionIds(page)).containsExactlyInAnyOrder(c.a, c.c);
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    @Transactional
    void anEmptySlugSelectionClearsTheFilterRatherThanMatchingNothing() {
        // The trap in the criterion: "no slugs" reads as "do not filter on slug". A caller with nothing to look
        // up must skip the query — asserted here so the contract is a test, not a comment.
        seedCatalog();

        assertThat(list(LiveExcursionSearch.builder().slugs(Set.of()).build()).getTotalElements()).isEqualTo(3);
    }

    @Test
    @Transactional
    void pagesResultsWithATotalCount() {
        seedCatalog();

        Page<LiveExcursionDetail> firstPage = queries.getPaginated(
                LiveExcursionSearch.empty(), LiveExcursionSort.builder().priceLowToHigh().build(),
                PageRequest.of(0, 2));

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent()).hasSize(2);
    }

    @Test
    @Transactional
    void ranksByRelevanceToTheVisitorsLocationOverPopularity() {
        UUID hotelArea = UUID.randomUUID();
        UUID homeCity = UUID.randomUUID();   // the visitor's city
        UUID nearbyCity = UUID.randomUUID();
        UUID farCity = UUID.randomUUID();
        UUID otherCity = UUID.randomUUID();  // where the door-to-door excursion happens to be
        UUID supplier = UUID.randomUUID();

        // A transfer FROM the visitor's hotel area (door-to-door) — the strongest signal (+100), even in another city.
        UUID pickup = seed("Door To Door", ExcursionType.SHARED, TransferRequirement.OPTIONAL, Set.of(Language.ENGLISH),
                Set.of(UUID.randomUUID()), otherCity, supplier, List.of(areaTransfer(hotelArea)), true,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR), SocialProof.none());
        // In the visitor's city (+50).
        UUID sameCity = seed("In Your City", ExcursionType.SHARED, TransferRequirement.OPTIONAL, Set.of(Language.ENGLISH),
                Set.of(UUID.randomUUID()), homeCity, supplier, List.of(), true,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR), SocialProof.none());
        // In a nearby city (+20).
        UUID nearby = seed("Nearby", ExcursionType.SHARED, TransferRequirement.OPTIONAL, Set.of(Language.ENGLISH),
                Set.of(UUID.randomUUID()), nearbyCity, supplier, List.of(), true,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR), SocialProof.none());
        // Far and unrelated (0) — but by far the MOST booked, to prove relevance beats popularity.
        UUID far = seed("Far But Popular", ExcursionType.SHARED, TransferRequirement.OPTIONAL, Set.of(Language.ENGLISH),
                Set.of(UUID.randomUUID()), farCity, supplier, List.of(), true,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR), new SocialProof(1000, 0, 0, 0, null, null));

        LiveExcursionSort byPopularity = LiveExcursionSort.builder().bookingCount().build();
        LocationContext context = new LocationContext(hotelArea, homeCity, Set.of(nearbyCity));

        // With the visitor's context: relevance leads (100 > 50 > 20 > 0), so the most-booked far one ranks LAST.
        Page<LiveExcursionDetail> ranked = queries.getPaginated(
                LiveExcursionSearch.empty(), byPopularity, context, PageRequest.of(0, 50));
        assertThat(excursionIds(ranked)).containsExactly(pickup, sameCity, nearby, far);

        // Without a context (null): it is a plain popularity rail — the most-booked far one ranks FIRST.
        Page<LiveExcursionDetail> plain = queries.getPaginated(
                LiveExcursionSearch.empty(), byPopularity, PageRequest.of(0, 50));
        assertThat(excursionIds(plain).get(0)).isEqualTo(far);
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────────────

    private Page<LiveExcursionDetail> list(LiveExcursionSearch search) {
        return queries.getPaginated(search, LiveExcursionSort.empty(), PageRequest.of(0, 50));
    }

    private Page<LiveExcursionDetail> sorted(LiveExcursionSort sort) {
        return queries.getPaginated(LiveExcursionSearch.empty(), sort, PageRequest.of(0, 50));
    }

    private static List<UUID> excursionIds(Page<LiveExcursionDetail> page) {
        return page.getContent().stream().map(d -> d.live().excursionId()).toList();
    }

    /** A, B, C — three live excursions with distinguishing attributes; ids returned for the assertions. */
    private Catalog seedCatalog() {
        Catalog c = new Catalog(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID());

        c.a = seed("Sunset Felucca Cruise", ExcursionType.SHARED, TransferRequirement.OPTIONAL,
                Set.of(Language.ENGLISH, Language.GERMAN), Set.of(c.catA), c.cityCairo, c.supX,
                List.of(areaTransfer(c.areaHurghada)), true,
                FromPrice.withOffer(new BigDecimal("100.00"), new BigDecimal("80.00"),
                        OfferKind.PERCENTAGE_DISCOUNT, Currency.EUR),
                new SocialProof(50, 5, 10, 1, new BigDecimal("4.50"), null));
        c.b = seed("Pyramids Private Tour", ExcursionType.PRIVATE, TransferRequirement.UNAVAILABLE,
                Set.of(Language.FRENCH), Set.of(c.catB), c.cityLuxor, c.supY, List.of(), false,
                FromPrice.of(new BigDecimal("200.00"), Currency.EUR),
                new SocialProof(200, 20, 5, 0, new BigDecimal("3.00"), null));
        c.c = seed("Desert Safari", ExcursionType.SHARED, TransferRequirement.REQUIRED,
                Set.of(Language.ENGLISH), Set.of(c.catA, c.catC), c.cityCairo, c.supX,
                List.of(areaTransfer(c.areaSharm)), true,
                FromPrice.of(new BigDecimal("50.00"), Currency.EUR),
                new SocialProof(10, 1, 2, 0, new BigDecimal("5.00"), null));
        return c;
    }

    private UUID seed(String title, ExcursionType type, TransferRequirement transfer, Set<Language> guides,
            Set<UUID> categories, UUID cityId, UUID supplierId, List<ExcursionBuilder.AreaTransferInput> areas,
            boolean childrenAllowed, FromPrice fromPrice, SocialProof socialProof) {
        UUID id = UUID.randomUUID();
        // Full English content so the recomputed content_languages is [ENGLISH] (it is the intersection of the
        // languages present in the title and every required field).
        ExcursionBuilder builder = Excursion.builder(en(title),
                        type, transfer, SupplierInfo.of(supplierId), Currency.EUR)
                .id(id)
                .shortDescription(en("A lovely outing."))
                .longDescription(en("A longer description of the lovely outing."))
                .highlights(List.of(en("Sweeping views"), en("A local guide")))
                .itinerary(List.of(new ItineraryStep.Texts(en("Departure"), en("Leave the hotel"))))
                .paxRange(new PaxRange(1, 20))
                .guideLanguages(guides)
                .categories(categories)
                .city(cityId)
                .areaTransfers(areas);
        if (!childrenAllowed) {
            builder.childAdmission(new ChildAdmission(false, 12));
        }
        em.persist(builder.build());
        em.flush();
        String slug = slugOf(id);
        // The base-currency sort key = the effective (after-offer, else list) amount; the fixtures are all EUR so it
        // equals the native amount, keeping the price-sort assertions valid.
        BigDecimal fromPriceBase = fromPrice == null ? null : (fromPrice.hasOffer() ? fromPrice.offerAmount() : fromPrice.amount());
        liveRepository.save(LiveExcursion.create(id, slug, type, transfer, ConfirmationMode.INSTANT, fromPrice,
                fromPriceBase, List.of(), socialProof));
        em.flush();
        return id;
    }

    private UUID seedRemoved() {
        UUID id = seed("Removed One", ExcursionType.SHARED, TransferRequirement.OPTIONAL, Set.of(Language.ENGLISH),
                Set.of(UUID.randomUUID()), UUID.randomUUID(), UUID.randomUUID(), List.of(), true,
                FromPrice.of(new BigDecimal("90.00"), Currency.EUR), SocialProof.none());
        LiveExcursion live = liveRepository.findLive(id).orElseThrow();
        live.takeOffSale();
        liveRepository.save(live);
        em.flush();
        return id;
    }

    private static ExcursionBuilder.AreaTransferInput areaTransfer(UUID areaId) {
        return new ExcursionBuilder.AreaTransferInput(areaId, new BigDecimal("10.00"), PickupTimeWindow.of(30, 45));
    }

    private static Translated<String> en(String text) {
        return new Translated<>(Map.of(Language.ENGLISH, text));
    }

    private String slugOf(UUID excursionId) {
        return em.createQuery("select e.slug.value from Excursion e where e.id = :id", String.class)
                .setParameter("id", excursionId)
                .getSingleResult();
    }

    /** Mutable holder for the seeded ids (fields assigned as each excursion is created). */
    private static final class Catalog {
        UUID a;
        UUID b;
        UUID c;
        final UUID catA;
        final UUID catB;
        final UUID catC;
        final UUID cityCairo;
        final UUID cityLuxor;
        final UUID supX;
        final UUID supY;
        final UUID areaHurghada;
        final UUID areaSharm;

        Catalog(UUID a, UUID b, UUID c, UUID catA, UUID catB, UUID catC, UUID cityCairo, UUID cityLuxor,
                UUID supX, UUID supY, UUID areaHurghada, UUID areaSharm) {
            this.a = a;
            this.b = b;
            this.c = c;
            this.catA = catA;
            this.catB = catB;
            this.catC = catC;
            this.cityCairo = cityCairo;
            this.cityLuxor = cityLuxor;
            this.supX = supX;
            this.supY = supY;
            this.areaHurghada = areaHurghada;
            this.areaSharm = areaSharm;
        }
    }
}
