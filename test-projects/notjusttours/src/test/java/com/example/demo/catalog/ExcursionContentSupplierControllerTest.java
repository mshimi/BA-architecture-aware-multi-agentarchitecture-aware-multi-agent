package com.example.demo.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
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
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for the supplier content-edit API over {@code /api/supplier/excursions/{id}/content}: a supplier may
 * edit its own excursion's content, but another supplier's excursion is invisible (404, not 403) — the use
 * case's ownership guard. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionContentSupplierControllerTest {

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

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asSupplier(B b, UUID supplierId) {
        return b.header("Authorization", supplierAuth(supplierId))
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private UUID seed(UUID supplierId, String englishTitle, String slug) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, englishTitle)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug(slug).orElseThrow().id();
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        UUID id = seed(UUID.randomUUID(), "My Tour", "my-tour");
        mockMvc.perform(patch("/api/supplier/excursions/" + id + "/content/short-description")
                        .header("Authorization", customerAuth())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":{\"ENGLISH\":\"x\"}}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void supplierEditsItsOwnExcursion() throws Exception {
        UUID mine = activeSupplier();
        UUID id = seed(mine, "My Sunset Tour", "my-sunset-tour");

        mockMvc.perform(asSupplier(patch("/api/supplier/excursions/" + id + "/content/short-description"), mine)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":{\"ENGLISH\":\"A calm sail.\"}}"))
                .andExpect(status().isNoContent());

        em.flush(); // make the edit visible to the jOOQ read below (single test tx)
        mockMvc.perform(get("/api/supplier/excursions/" + id).header("Authorization", supplierAuth(mine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortDescription.ENGLISH").value("A calm sail."));

        // title re-slug on an own excursion works
        mockMvc.perform(asSupplier(patch("/api/supplier/excursions/" + id + "/content/title"), mine)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":{\"value\":{\"ENGLISH\":\"Renamed Tour\"}},\"updateSlug\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("renamed-tour"));
    }

    @Test
    void anotherSuppliersExcursionIsNotFound() throws Exception {
        UUID mine = activeSupplier();
        UUID other = UUID.randomUUID();
        UUID rivalId = seed(other, "Rival Tour", "rival-tour");

        // editing a foreign excursion is a 404 (existence not disclosed), for both a plain field and the title
        mockMvc.perform(asSupplier(patch("/api/supplier/excursions/" + rivalId + "/content/short-description"), mine)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":{\"ENGLISH\":\"hijack\"}}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(asSupplier(patch("/api/supplier/excursions/" + rivalId + "/content/title"), mine)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":{\"value\":{\"ENGLISH\":\"Hijacked\"}},\"updateSlug\":true}"))
                .andExpect(status().isNotFound());
    }
}
