package com.example.demo.catalog;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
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
 * Web tests for the admin excursion read API over {@code /api/admin/excursions}: admin gating, the enriched
 * summary list (supplier name resolved) and the full detail (supplier + resolved category name), and a 404 for
 * an unknown id. Transactional (rolls back); persisted data is visible to the endpoint within the test's tx.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    SupplierUseCase supplierUseCase;

    @Autowired
    CategoryUseCase categoryUseCase;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private String adminAuth() {
        return "Bearer " + tokenFor(Role.ADMIN);
    }

    private UUID seedExcursion() {
        UUID supplierId = supplierUseCase.register(new SupplierUseCase.Register(
                "Red Sea Diving Co", "book@redsea.example", null, null, "EG", "We run dives.", null, "admin"));
        UUID categoryId = categoryUseCase.create(new CategoryUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, "Diving")), 0, null, "admin"));
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .supplierExcursionName("Felucca at dusk")
                .categories(Set.of(categoryId))
                .build();
        em.persist(excursion);
        em.flush();
        return supplierId;
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/excursions").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listReturnsEnrichedSummariesWithSupplierName() throws Exception {
        UUID supplierId = seedExcursion();

        mockMvc.perform(get("/api/admin/excursions?supplierId=" + supplierId).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title.ENGLISH").value("Sunset Felucca Cruise"))
                .andExpect(jsonPath("$.items[0].supplier.id").value(supplierId.toString()))
                .andExpect(jsonPath("$.items[0].supplier.companyName").value("Red Sea Diving Co"))
                .andExpect(jsonPath("$.items[0].supplier.country").value("EG"))
                // summary now carries these constraint fields
                .andExpect(jsonPath("$.items[0].transferRequirement").value("OPTIONAL"))
                .andExpect(jsonPath("$.items[0].costCurrency").value("EUR"))
                // but genuinely detail-only fields are still omitted (one view type, @JsonInclude(NON_NULL))
                .andExpect(jsonPath("$.items[0].cancellation").doesNotExist())
                .andExpect(jsonPath("$.items[0].categories").doesNotExist());
    }

    @Test
    void detailReturnsResolvedSupplierAndCategory() throws Exception {
        UUID supplierId = seedExcursion();
        String id = com.jayway.jsonpath.JsonPath.read(
                mockMvc.perform(get("/api/admin/excursions?supplierId=" + supplierId).header("Authorization", adminAuth()))
                        .andReturn().getResponse().getContentAsString(),
                "$.items[0].id");

        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("sunset-felucca-cruise"))
                .andExpect(jsonPath("$.transferRequirement").value("OPTIONAL")) // detail shape includes it
                .andExpect(jsonPath("$.supplier.companyName").value("Red Sea Diving Co"))
                .andExpect(jsonPath("$.supplier.status").value("ACTIVE"))
                .andExpect(jsonPath("$.categories[0].name.ENGLISH").value("Diving"));
    }

    @Test
    void nameFilterMatchesTitleOrSupplierGivenName() throws Exception {
        seedExcursion(); // title "Sunset Felucca Cruise", supplierExcursionName "Felucca at dusk"

        // the admin's single name box searches both fields (OR): a term in the title only still matches
        mockMvc.perform(get("/api/admin/excursions?name=Sunset").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        // a term in the supplier-given name only (title has no "dusk"), case-insensitive
        mockMvc.perform(get("/api/admin/excursions?name=DUSK").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.total").value(1));
        // a term in neither
        mockMvc.perform(get("/api/admin/excursions?name=Zzznope").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void detailResolvesBySlug() throws Exception {
        seedExcursion();

        mockMvc.perform(get("/api/admin/excursions/sunset-felucca-cruise").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("sunset-felucca-cruise"))
                .andExpect(jsonPath("$.supplier.companyName").value("Red Sea Diving Co"));
    }

    @Test
    void unknownIdOrSlugIs404() throws Exception {
        mockMvc.perform(get("/api/admin/excursions/" + UUID.randomUUID()).header("Authorization", adminAuth()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/excursions/no-such-slug").header("Authorization", adminAuth()))
                .andExpect(status().isNotFound());
    }
}
