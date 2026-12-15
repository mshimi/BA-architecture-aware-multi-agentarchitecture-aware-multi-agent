package com.example.demo.analytics;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin analytics read: seeded {@code excursion_visits} rows fold into the excursion-visit report, filtered by
 * excursion / visitor type / device; and the surface is admin-only. Assertions are scoped by excursion id so they're
 * robust to any other rows in the shared test database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnalyticsAdminControllerTest {

    private final UUID excursionA = UUID.randomUUID();
    private final UUID excursionB = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    DSLContext dsl;

    private String tokenFor(Role role) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("u@example.com"), "U", role, null, false));
    }

    private void visit(UUID excursion, String visitorType, String device) {
        dsl.insertInto(table("excursion_visits"))
                .set(field("id"), UUID.randomUUID())
                .set(field("excursion_id"), excursion)
                .set(field("user_id"), UUID.randomUUID())
                .set(field("visitor_type"), visitorType)
                .set(field("device"), device)
                .set(field("language"), "en")
                .set(field("country"), "EG")
                .set(field("viewed_at"), OffsetDateTime.now())
                .execute();
    }

    @BeforeEach
    void seedVisits() {
        visit(excursionA, "CUSTOMER", "MOBILE");
        visit(excursionA, "CUSTOMER", "MOBILE");
        visit(excursionA, "GUEST", "WEB");
        visit(excursionB, "CUSTOMER", "MOBILE");
    }

    @Test
    void reportsPerExcursionCounts() throws Exception {
        mockMvc.perform(get("/api/admin/analytics/excursion-visits?excursionId=" + excursionA)
                        .header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.byExcursion.length()").value(1))
                .andExpect(jsonPath("$.byExcursion[0].excursionId").value(excursionA.toString()))
                .andExpect(jsonPath("$.byExcursion[0].visits").value(3));

        mockMvc.perform(get("/api/admin/analytics/excursion-visits?excursionId=" + excursionB)
                        .header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void filtersByVisitorTypeAndDevice() throws Exception {
        mockMvc.perform(get("/api/admin/analytics/excursion-visits?excursionId=" + excursionA + "&visitorType=CUSTOMER")
                        .header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get("/api/admin/analytics/excursion-visits?excursionId=" + excursionA + "&device=WEB")
                        .header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void theSurfaceIsAdminOnly() throws Exception {
        mockMvc.perform(get("/api/admin/analytics/excursion-visits")
                        .header("Authorization", tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }
}
