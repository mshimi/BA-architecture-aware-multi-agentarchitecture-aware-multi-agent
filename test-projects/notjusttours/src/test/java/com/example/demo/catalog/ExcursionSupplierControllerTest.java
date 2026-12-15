package com.example.demo.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.Duration;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import com.example.demo.supplier.SupplierUseCase;
import jakarta.persistence.EntityManager;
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
 * Web tests for the supplier excursion read API over {@code /api/supplier/excursions}: role gating, that the
 * list is scoped to the caller's own excursions (with the supplier block omitted), that a supplier can fetch its
 * own excursion by id and slug, and that another supplier's excursion is invisible (404, not 403). Transactional
 * (rolls back); persisted data is visible to the endpoint within the test's tx.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionSupplierControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    SupplierUseCase supplierUseCase;

    /**
     * A real ACTIVE supplier row: supplier tokens only pass the {@code @CurrentSupplier} gate when the
     * supplier exists and is active (supplier F5) — a bare random UUID in the token is a 403 now.
     */
    private UUID activeSupplier() {
        return supplierUseCase.register(new SupplierUseCase.Register(
                "Supplier " + UUID.randomUUID(), "s@example.com", null, null, "EG", "Test supplier.",
                null, "test"));
    }

    private String supplierAuth(UUID supplierId) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("supplier@example.com"), "Supplier", Role.SUPPLIER,
                supplierId, false));
    }

    private String customerAuth() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("cust@example.com"), "Cust", Role.CUSTOMER, null, false));
    }

    private void persist(UUID supplierId, String title) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/supplier/excursions").header("Authorization", customerAuth()))
                .andExpect(status().isForbidden());
    }

    @Test
    void listReturnsOnlyOwnExcursions() throws Exception {
        UUID mine = activeSupplier();
        UUID other = UUID.randomUUID();
        persist(mine, "My Sunset Tour");
        persist(other, "Rival Tour");

        mockMvc.perform(get("/api/supplier/excursions").header("Authorization", supplierAuth(mine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].slug").value("my-sunset-tour"))
                .andExpect(jsonPath("$.items[0].supplier").doesNotExist()); // omitted for the supplier portal
    }

    @Test
    void summaryCarriesConstraintFields() throws Exception {
        UUID mine = activeSupplier();
        Translated<String> english = new Translated<>(Map.of(Language.ENGLISH, "English text"));
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "My Sunset Tour")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(mine), Currency.EUR)
                .paxRange(new PaxRange(2, 8))
                .duration(new Duration(120))
                .limited(true)
                .childAdmission(ChildAdmission.defaultAdmission()) // children allowed, no min age
                // full English content so contentLanguages resolves to [ENGLISH] (all required fields present)
                .shortDescription(english)
                .longDescription(english)
                .highlights(List.of(english))
                .itinerary(List.of(new ItineraryStep.Texts(english, english)))
                .build();
        em.persist(excursion);
        em.flush();

        mockMvc.perform(get("/api/supplier/excursions").header("Authorization", supplierAuth(mine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].transferRequirement").value("OPTIONAL"))
                .andExpect(jsonPath("$.items[0].costCurrency").value("EUR"))
                .andExpect(jsonPath("$.items[0].limited").value(true))
                .andExpect(jsonPath("$.items[0].childrenAllowed").value(true))
                .andExpect(jsonPath("$.items[0].minPax").value(2))
                .andExpect(jsonPath("$.items[0].maxPax").value(8))
                .andExpect(jsonPath("$.items[0].durationMinutes").value(120))
                .andExpect(jsonPath("$.items[0].contentLanguages[0]").value("ENGLISH"))
                .andExpect(jsonPath("$.items[0].supplier").doesNotExist()); // still no supplier block
    }

    @Test
    void ownExcursionIsVisibleByIdAndSlug() throws Exception {
        UUID mine = activeSupplier();
        persist(mine, "My Sunset Tour");
        UUID id = queries.bySlug("my-sunset-tour").orElseThrow().id();

        mockMvc.perform(get("/api/supplier/excursions/my-sunset-tour").header("Authorization", supplierAuth(mine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("my-sunset-tour"))
                .andExpect(jsonPath("$.supplier").doesNotExist());
        mockMvc.perform(get("/api/supplier/excursions/" + id).header("Authorization", supplierAuth(mine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("my-sunset-tour"));
    }

    @Test
    void anotherSuppliersExcursionIsNotFound() throws Exception {
        UUID mine = activeSupplier();
        UUID other = UUID.randomUUID();
        persist(other, "Rival Tour");
        UUID rivalId = queries.bySlug("rival-tour").orElseThrow().id();

        // by slug and by id, a foreign excursion is invisible (404, not 403 â€” existence not disclosed)
        mockMvc.perform(get("/api/supplier/excursions/rival-tour").header("Authorization", supplierAuth(mine)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/supplier/excursions/" + rivalId).header("Authorization", supplierAuth(mine)))
                .andExpect(status().isNotFound());
    }
}
