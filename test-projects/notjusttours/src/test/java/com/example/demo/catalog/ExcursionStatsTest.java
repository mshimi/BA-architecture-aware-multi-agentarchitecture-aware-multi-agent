package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.views.ExcursionStats;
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
 * The admin dashboard overview endpoint / query: aggregate counts across the whole catalog (admin) and scoped to
 * one supplier (supplier portal). Verifies the counts against a known seeded set and the two endpoints' wiring.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionStatsTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    TokenService tokenService;

    private final UUID supplierA = UUID.randomUUID();
    private final UUID supplierB = UUID.randomUUID();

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

    @Test
    void globalStatsCountEveryStateAndBreakdown() {
        seedAll();

        ExcursionStats stats = queries.stats(null);

        assertThat(stats.total()).isEqualTo(5);
        assertThat(stats.byStatus()).containsEntry(ExcursionStatus.DRAFT, 1L)
                .containsEntry(ExcursionStatus.PENDING, 1L)
                .containsEntry(ExcursionStatus.PUBLISHED, 2L)
                .containsEntry(ExcursionStatus.UNPUBLISHED, 0L) // a state with none still has an entry
                .containsEntry(ExcursionStatus.REJECTED, 1L);
        assertThat(stats.byType()).containsEntry(ExcursionType.SHARED, 3L).containsEntry(ExcursionType.PRIVATE, 2L);
        assertThat(stats.byTransferRequirement()).containsEntry(TransferRequirement.OPTIONAL, 5L)
                .containsEntry(TransferRequirement.REQUIRED, 0L);
        assertThat(stats.suppliers()).isEqualTo(2);
        assertThat(stats.limited()).isEqualTo(1);
        assertThat(stats.childrenAllowed()).isEqualTo(4);
    }

    @Test
    void supplierScopedStatsCountOnlyThatSupplier() {
        seedAll();

        ExcursionStats stats = queries.stats(supplierA);

        assertThat(stats.total()).isEqualTo(3); // draft + published + rejected
        assertThat(stats.byStatus()).containsEntry(ExcursionStatus.DRAFT, 1L)
                .containsEntry(ExcursionStatus.PUBLISHED, 1L)
                .containsEntry(ExcursionStatus.REJECTED, 1L)
                .containsEntry(ExcursionStatus.PENDING, 0L);
        assertThat(stats.byType()).containsEntry(ExcursionType.SHARED, 2L).containsEntry(ExcursionType.PRIVATE, 1L);
        assertThat(stats.suppliers()).isEqualTo(1);
    }

    @Test
    void adminEndpointReturnsTheWholeCatalog() throws Exception {
        seedAll();
        em.flush();

        mockMvc.perform(get("/api/admin/excursions/stats").header("Authorization", token(Role.ADMIN, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.byStatus.PUBLISHED").value(2))
                .andExpect(jsonPath("$.byStatus.UNPUBLISHED").value(0))
                .andExpect(jsonPath("$.byType.SHARED").value(3))
                .andExpect(jsonPath("$.suppliers").value(2));
    }

    @Test
    void supplierEndpointIsScopedToTheCaller() throws Exception {
        UUID caller = activeSupplier(); // the endpoint resolves @CurrentSupplier — needs a real ACTIVE row
        seedAll(caller);
        em.flush();

        mockMvc.perform(get("/api/supplier/excursions/stats").header("Authorization", token(Role.SUPPLIER, caller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.byStatus.PUBLISHED").value(1));
    }

    /** supplier a: DRAFT+limited, PUBLISHED, REJECTED. supplierB: PENDING, PUBLISHED+no-children. */
    private void seedAll() {
        seedAll(supplierA);
    }

    private void seedAll(UUID a) {
        seed(ExcursionStatus.DRAFT, ExcursionType.SHARED, a, true, true, "Alpha");
        seed(ExcursionStatus.PUBLISHED, ExcursionType.SHARED, a, false, true, "Bravo");
        seed(ExcursionStatus.REJECTED, ExcursionType.PRIVATE, a, false, true, "Charlie");
        seed(ExcursionStatus.PENDING, ExcursionType.PRIVATE, supplierB, false, true, "Delta");
        seed(ExcursionStatus.PUBLISHED, ExcursionType.SHARED, supplierB, false, false, "Echo");
        em.flush();
    }

    private void seed(ExcursionStatus target, ExcursionType type, UUID supplierId,
                      boolean limited, boolean children, String title) {
        Excursion e = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        type, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .limited(limited)
                .childAdmission(children ? ChildAdmission.defaultAdmission() : new ChildAdmission(false, 18))
                .build();
        switch (target) {
            case DRAFT -> { }
            case PENDING -> e.submitForReview();
            case PUBLISHED -> { e.submitForReview(); e.publish("admin"); }
            case UNPUBLISHED -> { e.submitForReview(); e.publish("admin"); e.unpublish(); }
            case REJECTED -> { e.submitForReview(); e.reject("not yet"); }
        }
        em.persist(e);
    }

    private String token(Role role, UUID supplierId) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("u@example.com"), "U", role, supplierId, false));
    }
}
