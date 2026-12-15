package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.shared.inputs.Email;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RegistrationSecurityWebTest {

    private static final String BASE = "/api/admin/registration-security/attempts";
    private static final String VIEW = "VIEW_REGISTRATION_SECURITY";
    private static final String CLIENT = "a".repeat(64);

    @Autowired MockMvc mvc;
    @Autowired TokenService tokens;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;

    @Test
    void requiresAnAdminWithTheViewPermission() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE).header("Authorization", token(Role.ADMIN, Set.of())))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE).header("Authorization",
                        token(Role.ADMIN, Set.of("MANAGE_REGISTRATION_SECURITY"))))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE).header("Authorization", token(Role.CUSTOMER, Set.of(VIEW))))
                .andExpect(status().isForbidden());
    }

    @Test
    void listsNewestFirstAndFiltersRelatedAttempts() throws Exception {
        Instant now = Instant.now(clock);
        seed(now.minusSeconds(120), "CREATED", 201, true);
        seed(now, "RATE_LIMITED", 429, null);
        jdbc.update("""
                update registration_attempts set source = 'GOOGLE'
                where client_hash = ? and outcome = 'CREATED'
                """, CLIENT);
        String authorization = token(Role.ADMIN, Set.of(VIEW));

        mvc.perform(get(BASE).header("Authorization", authorization)
                        .param("clientHash", CLIENT).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].outcome").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.items[0].source").value("EMAIL"))
                .andExpect(jsonPath("$.loggingEnabled").value(false));
        mvc.perform(get(BASE).header("Authorization", authorization)
                        .param("clientHash", CLIENT).param("size", "1").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].outcome").value("CREATED"));
        mvc.perform(get(BASE).header("Authorization", authorization)
                        .param("clientHash", CLIENT).param("honeypotFilled", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get(BASE).header("Authorization", authorization)
                        .param("clientHash", CLIENT).param("outcome", "RATE_LIMITED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get(BASE).header("Authorization", authorization)
                        .param("clientHash", CLIENT).param("source", "GOOGLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].source").value("GOOGLE"))
                .andExpect(jsonPath("$.items[0].outcome").value("CREATED"));
    }

    @Test
    void rejectsInvalidFiltersAndUnboundedQueries() throws Exception {
        String authorization = token(Role.ADMIN, Set.of(VIEW));
        for (String[] parameter : new String[][] {
                {"ipHash", "' or true --"}, {"page", "-1"}, {"size", "101"},
                {"page", "1001"}, {"outcome", "UNKNOWN"}, {"source", "UNKNOWN"}
        }) {
            mvc.perform(get(BASE).header("Authorization", authorization)
                            .param(parameter[0], parameter[1]))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get(BASE).header("Authorization", authorization)
                        .param("from", "2025-01-01").param("till", "2025-12-31"))
                .andExpect(status().isBadRequest());
    }

    private String token(Role role, Set<String> permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(UUID.randomUUID(),
                new Email("security-admin@example.com"), "Security admin", role, null, false), permissions);
    }

    @Test
    void accountFilterIncludesOlderRetainedSignupEvidenceButNeverOtherAccounts() throws Exception {
        UUID account = UUID.randomUUID();
        seed(Instant.now(clock).minusSeconds(30L * 86400), "CREATED", 201, false);
        jdbc.update("update registration_attempts set user_id = ? where client_hash = ?", account, CLIENT);
        seed(Instant.now(clock), "RATE_LIMITED", 429, null);
        mvc.perform(get(BASE).header("Authorization", token(Role.ADMIN, Set.of(VIEW)))
                        .param("userId", account.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].userId").value(account.toString()))
                .andExpect(jsonPath("$.items[0].outcome").value("CREATED"));
        mvc.perform(get(BASE).header("Authorization", token(Role.ADMIN, Set.of(VIEW)))
                        .param("userId", "invalid"))
                .andExpect(status().isBadRequest());
    }

    private void seed(Instant occurredAt, String outcome, int status, Boolean honeypot) {
        jdbc.update("""
                insert into registration_attempts
                    (id, occurred_at, duration_ms, http_status, outcome, client_hash, honeypot_filled)
                values (?, ?, 10, ?, ?, ?, ?)
                """, UUID.randomUUID(), OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC),
                status, outcome, CLIENT, honeypot);
    }
}
