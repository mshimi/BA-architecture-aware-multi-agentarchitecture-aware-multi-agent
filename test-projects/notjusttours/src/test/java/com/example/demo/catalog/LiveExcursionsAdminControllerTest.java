package com.example.demo.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import com.example.demo.supplier.SupplierUseCase;
import jakarta.persistence.EntityManager;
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
 * Web tests for the admin live-excursions read API over {@code /api/admin/live-excursions}: admin gating, the
 * enriched {@link com.example.demo.catalog.internal.web.views.LiveExcursionView} list (the excursion fields flat
 * plus a {@code live} block), the full detail by slug, and a 404 for an unknown slug. Transactional (rolls back);
 * persisted data is visible to the endpoint within the test's tx.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LiveExcursionsAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    SupplierUseCase supplierUseCase;

    @Autowired
    LiveExcursionRepository liveRepository;

    @Autowired
    CategoryUseCase categoryUseCase;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private String adminAuth() {
        return "Bearer " + tokenFor(Role.ADMIN);
    }

    /** Registers a supplier, persists an excursion, and makes it live with a discounted from-price. Returns its slug. */
    private String seedLiveExcursion() {
        UUID supplierId = supplierUseCase.register(new SupplierUseCase.Register(
                "Red Sea Diving Co", "book@redsea.example", null, null, "EG", "We run dives.", null, "admin"));
        UUID categoryId = categoryUseCase.create(new CategoryUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, "Diving")), 0, null, "admin"));
        UUID excursionId = UUID.randomUUID();
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .id(excursionId)
                .shortDescription(new Translated<>(Map.of(Language.ENGLISH, "A calm evening sail.")))
                .categories(Set.of(categoryId))
                .build();
        em.persist(excursion);
        em.flush();
        String slug = em.createQuery("select e.slug.value from Excursion e where e.id = :id", String.class)
                .setParameter("id", excursionId)
                .getSingleResult();
        liveRepository.save(LiveExcursion.create(excursionId, slug, ExcursionType.SHARED,
                TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT,
                FromPrice.withOffer(new BigDecimal("100.00"), new BigDecimal("80.00"),
                        OfferKind.PERCENTAGE_DISCOUNT, Currency.EUR),
                new BigDecimal("80.00"), List.of(), new SocialProof(50, 5, 10, 1, new BigDecimal("4.50"), null)));
        em.flush();
        return slug;
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/live-excursions")
                        .header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listReturnsLiveCardsWithFlatExcursionFieldsAndTheLiveBlock() throws Exception {
        seedLiveExcursion();

        mockMvc.perform(get("/api/admin/live-excursions").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                // excursion fields are FLAT (unwrapped), not nested under an "excursion" key
                .andExpect(jsonPath("$.items[0].slug").value("sunset-felucca-cruise"))
                .andExpect(jsonPath("$.items[0].type").value("SHARED"))
                .andExpect(jsonPath("$.items[0].excursion").doesNotExist())
                // supplier resolved (summary enrichment)
                .andExpect(jsonPath("$.items[0].supplier.companyName").value("Red Sea Diving Co"))
                // storefront-card marketing extras carried on the paginated card
                .andExpect(jsonPath("$.items[0].shortDescription.ENGLISH").value("A calm evening sail."))
                .andExpect(jsonPath("$.items[0].categories[0].name.ENGLISH").value("Diving"))
                .andExpect(jsonPath("$.items[0].cancellation.name").value("Standard"))
                .andExpect(jsonPath("$.items[0].childrenAllowed").value(true))
                // the live projection is nested under "live"
                .andExpect(jsonPath("$.items[0].live.state").value("LIVE"))
                // curated padding (50) + earned bookings (5) — the display sum, matching the sort
                .andExpect(jsonPath("$.items[0].live.bookingCount").value(55))
                .andExpect(jsonPath("$.items[0].live.fromPrice").exists())
                .andExpect(jsonPath("$.items[0].live.fromPriceAfterOffer").exists());
    }

    @Test
    void detailBySlugReturnsTheFullLiveView() throws Exception {
        String slug = seedLiveExcursion();

        mockMvc.perform(get("/api/admin/live-excursions/" + slug).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("sunset-felucca-cruise")) // flat excursion field
                .andExpect(jsonPath("$.supplier.companyName").value("Red Sea Diving Co")) // detail enrichment
                .andExpect(jsonPath("$.live.state").value("LIVE"))
                .andExpect(jsonPath("$.live.fromPriceAfterOffer").exists());
    }

    @Test
    void unknownSlugIs404() throws Exception {
        mockMvc.perform(get("/api/admin/live-excursions/no-such-slug").header("Authorization", adminAuth()))
                .andExpect(status().isNotFound());
    }
}
