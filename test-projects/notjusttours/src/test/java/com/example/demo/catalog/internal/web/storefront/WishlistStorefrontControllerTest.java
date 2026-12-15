package com.example.demo.catalog.internal.web.storefront;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The wishlist read — {@code GET /api/public/live-excursions/favorites} — driven end to end: excursions are liked
 * through the real {@code /api/favorites} endpoint, then read back as storefront cards.
 *
 * <p>Three things are the controller's own and cannot be asserted at the query layer, so they are asserted here:
 *
 * <ul>
 *   <li><strong>Order.</strong> Most-recently-liked first. The order lives in the {@code favorites} module and is
 *       reapplied in Java — no column in the live projection carries it, so nothing else can be relied on.</li>
 *   <li><strong>Dead likes vanish.</strong> A like whose excursion is no longer live is dropped rather than
 *       rendered, and the total counts what is actually on the page.</li>
 *   <li><strong>No visitor, no wishlist.</strong> A tokenless request answers an empty page — not, through some
 *       unfiltered query, the entire catalog.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WishlistStorefrontControllerTest {

    private static final String WISHLIST = "/api/public/live-excursions/favorites";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    EntityManager em;

    @Autowired
    LiveExcursionRepository liveRepository;

    @Autowired
    TokenService tokenService;

    @Test
    void listsTheVisitorsLikesMostRecentlyLikedFirst() throws Exception {
        String slugA = seedLive("Sunset Felucca Cruise");
        String slugB = seedLive("Pyramids Private Tour");
        String slugC = seedLive("Desert Safari");
        String token = customerToken();

        like(token, slugA);
        like(token, slugB);
        like(token, slugC);

        mockMvc.perform(get(WISHLIST).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                // Reverse of the liking order — the newest like leads.
                .andExpect(jsonPath("$.items[0].slug").value(slugC))
                .andExpect(jsonPath("$.items[1].slug").value(slugB))
                .andExpect(jsonPath("$.items[2].slug").value(slugA))
                // Every card on this page is by definition liked, so the heart must be filled on all of them.
                .andExpect(jsonPath("$.items[0].liked").value(true));
    }

    @Test
    void dropsALikeWhoseExcursionIsNoLongerLive() throws Exception {
        String stillLive = seedLive("Sunset Felucca Cruise");
        UUID pulledId = UUID.randomUUID();
        String pulled = seedLive("Pyramids Private Tour", pulledId);
        String token = customerToken();

        like(token, stillLive);
        like(token, pulled);
        takeOffSale(pulledId);

        mockMvc.perform(get(WISHLIST).header("Authorization", token))
                .andExpect(status().isOk())
                // The like survives in the favourites module — it is simply not renderable, so it is not rendered,
                // and the total agrees with what is on the page rather than with how many rows were liked.
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].slug").value(stillLive));
    }

    @Test
    void aVisitorWithNoLikesGetsAnEmptyPage() throws Exception {
        seedLive("Sunset Felucca Cruise");

        mockMvc.perform(get(WISHLIST).header("Authorization", customerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void aRequestWithNoTokenAtAllGetsAnEmptyPageRatherThanTheWholeCatalog() throws Exception {
        // The endpoint is on the token-blind /api/public/** path, so an absent token resolves to a null visitor
        // instead of a 401. Answering "no wishlist" is right; answering with an unfiltered listing would not be.
        seedLive("Sunset Felucca Cruise");

        mockMvc.perform(get(WISHLIST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    // ── fixtures ─────────────────────────────────────────────────────────────────────────────────────────

    private void like(String token, String slug) throws Exception {
        mockMvc.perform(put("/api/favorites/{slug}", slug)
                        .header("Authorization", token)
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isNoContent());
    }

    private String customerToken() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("wishlist@example.com"), "Wish", Role.CUSTOMER, null, false));
    }

    private String seedLive(String title) {
        return seedLive(title, UUID.randomUUID());
    }

    /** One live excursion with enough content to be renderable; returns its storefront slug. */
    private String seedLive(String title, UUID id) {
        ExcursionBuilder builder = Excursion.builder(en(title), ExcursionType.SHARED,
                        TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()), Currency.EUR)
                .id(id)
                .shortDescription(en("A lovely outing."))
                .longDescription(en("A longer description of the lovely outing."))
                .highlights(List.of(en("Sweeping views")))
                .itinerary(List.of(new ItineraryStep.Texts(en("Departure"), en("Leave the hotel"))))
                .paxRange(new PaxRange(1, 20))
                .guideLanguages(Set.of(Language.ENGLISH))
                .categories(Set.of(UUID.randomUUID()))
                .city(UUID.randomUUID())
                .areaTransfers(List.of());
        em.persist(builder.build());
        em.flush();

        String slug = slugOf(id);
        BigDecimal amount = new BigDecimal("100.00");
        liveRepository.save(LiveExcursion.create(id, slug, ExcursionType.SHARED, TransferRequirement.OPTIONAL,
                ConfirmationMode.INSTANT, FromPrice.of(amount, Currency.EUR), amount, List.of(), SocialProof.none()));
        em.flush();
        return slug;
    }

    private void takeOffSale(UUID excursionId) {
        LiveExcursion live = liveRepository.findLive(excursionId).orElseThrow();
        live.takeOffSale();
        liveRepository.save(live);
        em.flush();
    }

    private String slugOf(UUID excursionId) {
        return em.createQuery("select e.slug.value from Excursion e where e.id = :id", String.class)
                .setParameter("id", excursionId)
                .getSingleResult();
    }

    private static Translated<String> en(String text) {
        return new Translated<>(Map.of(Language.ENGLISH, text));
    }
}
