package com.example.demo.iam;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerCleanupSearchWebTest {

    private static final String PATH = "/api/admin/customers/cleanup";
    private static final String PERMISSION = "DELETE_UNVERIFIED_CUSTOMERS";

    @Autowired MockMvc mvc;
    @Autowired TokenService tokens;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;

    @Test
    void requiresAdminRoleAndCleanupPermission() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).header("Authorization", token(Role.ADMIN, Set.of())))
                .andExpect(status().isForbidden());
        mvc.perform(get(PATH).header("Authorization",
                        token(Role.ADMIN, Set.of("VIEW_REGISTRATION_SECURITY"))))
                .andExpect(status().isForbidden());
        mvc.perform(get(PATH).header("Authorization",
                        token(Role.CUSTOMER, Set.of(PERMISSION))))
                .andExpect(status().isForbidden());
    }

    @Test
    void suppliesDefaultFiltersAndDisablesCaching() throws Exception {
        mvc.perform(get(PATH).header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.createdWithinHours").value(168))
                .andExpect(jsonPath("$.minimumAgeHours").value(24))
                .andExpect(jsonPath("$.asOf").exists())
                .andExpect(jsonPath("$.createdFrom").exists())
                .andExpect(jsonPath("$.createdThrough").exists())
                .andExpect(jsonPath("$.results.page").value(0))
                .andExpect(jsonPath("$.results.size").value(20));
    }

    @Test
    void pagesThroughEligibleAndProtectedAccountsUsingTheSameTimeWindow() throws Exception {
        Instant asOf = clock.instant().minusSeconds(60).truncatedTo(ChronoUnit.MICROS);
        UUID eligible = seed("PENDING_VERIFICATION", asOf.minusSeconds(90 * 60));
        UUID protectedAccount = seed("PENDING_VERIFICATION", asOf.minusSeconds(100 * 60));
        seed("ACTIVE", asOf.minusSeconds(80 * 60));
        seed("PENDING_VERIFICATION", asOf.minusSeconds(30 * 60));
        seed("PENDING_VERIFICATION", asOf.minusSeconds(3 * 3600));
        jdbc.update("""
                insert into customer_favorites
                    (id, user_id, user_role, excursion_id, liked_at)
                values (?, ?, 'CUSTOMER', 'cleanup-test', current_timestamp)
                """, UUID.randomUUID(), protectedAccount);
        String authorization = adminToken();

        mvc.perform(get(PATH).header("Authorization", authorization)
                        .param("createdWithinHours", "2").param("minimumAgeHours", "1")
                        .param("asOf", asOf.toString()).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asOf").value(asOf.toString()))
                .andExpect(jsonPath("$.results.total").value(2))
                .andExpect(jsonPath("$.results.items[0].id").value(eligible.toString()))
                .andExpect(jsonPath("$.results.items[0].state").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.results.items[0].ageSeconds").value(5400))
                .andExpect(jsonPath("$.results.items[0].eligible").value(true))
                .andExpect(jsonPath("$.results.items[0].blockingReasons").isEmpty())
                .andExpect(jsonPath("$.results.items[0].passwordHash").doesNotExist());

        mvc.perform(get(PATH).header("Authorization", authorization)
                        .param("createdWithinHours", "2").param("minimumAgeHours", "1")
                        .param("asOf", asOf.toString()).param("size", "1").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asOf").value(asOf.toString()))
                .andExpect(jsonPath("$.results.total").value(2))
                .andExpect(jsonPath("$.results.items[0].id").value(protectedAccount.toString()))
                .andExpect(jsonPath("$.results.items[0].eligible").value(false))
                .andExpect(jsonPath("$.results.items[0].blockingReasons[0]")
                        .value("FAVORITES_HISTORY"));
    }

    @ParameterizedTest
    @CsvSource({
            "createdWithinHours,0", "createdWithinHours,8761",
            "minimumAgeHours,-1", "minimumAgeHours,168",
            "page,-1", "size,0", "size,101", "asOf,not-a-date"
    })
    void rejectsInvalidFilters(String parameter, String value) throws Exception {
        mvc.perform(get(PATH).header("Authorization", adminToken()).param(parameter, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    private UUID seed(String state, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Cleanup test', 0, 'CUSTOMER', 'EMAIL', ?, 0)
                """, id, id + "@example.invalid", state);
        jdbc.update("""
                insert into customer_profiles (user_id, created_at, version)
                values (?, ?, 0)
                """, id, OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC));
        return id;
    }

    private String adminToken() {
        return token(Role.ADMIN, Set.of(PERMISSION));
    }

    private String token(Role role, Set<String> permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(UUID.randomUUID(),
                new Email("cleanup-admin@example.invalid"), "Cleanup admin",
                role, null, false), permissions);
    }
}
