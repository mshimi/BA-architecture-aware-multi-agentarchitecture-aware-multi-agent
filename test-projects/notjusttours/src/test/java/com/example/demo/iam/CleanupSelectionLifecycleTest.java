package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CleanupSelectionLifecycleTest {

    private static final String PATH = "/api/admin/customers/cleanup/selections/";
    private static final String PERMISSION = "DELETE_UNVERIFIED_CUSTOMERS";

    @Autowired CleanupSelectionRepository selections;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;
    @Autowired Clock clock;
    @Autowired MockMvc mvc;
    @Autowired TokenService tokens;

    @Test
    void reviewsSavedIdsWithPaginationEvenWhenAnAccountIsMissing() throws Exception {
        UUID actor = UUID.randomUUID();
        UUID selection = seed(actor, now());
        String auth = token(actor, Role.ADMIN, Set.of(PERMISSION));

        mvc.perform(get(PATH + selection).param("page", "1").param("size", "1")
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.selection.status").value("PREPARED"))
                .andExpect(jsonPath("$.expired").value(false))
                .andExpect(jsonPath("$.progress.pending").value(2))
                .andExpect(jsonPath("$.items.total").value(2))
                .andExpect(jsonPath("$.items.items.length()").value(1))
                .andExpect(jsonPath("$.items.items[0].accountId").exists())
                .andExpect(jsonPath("$.items.items[0].email").doesNotExist());

        for (String size : List.of("0", "101")) {
            mvc.perform(get(PATH + selection).param("size", size)
                            .header("Authorization", auth))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get(PATH + selection).param("page", "-1")
                        .header("Authorization", auth))
                .andExpect(status().isBadRequest());
    }

    @Test
    void hidesOtherAdminsSelectionsAndMissingSelections() throws Exception {
        UUID selection = seed(UUID.randomUUID(), now());
        String auth = token(UUID.randomUUID(), Role.ADMIN, Set.of(PERMISSION));
        for (UUID id : List.of(selection, UUID.randomUUID())) {
            mvc.perform(get(PATH + id).header("Authorization", auth))
                    .andExpect(status().isNotFound());
            mvc.perform(confirm(id, "DELETE").header("Authorization", auth))
                    .andExpect(status().isNotFound());
        }
        assertThat(statusOf(selection)).isEqualTo("PREPARED");
    }

    @Test
    void requiresExactTextAndAuditsConfirmationOnlyOnce() throws Exception {
        UUID actor = UUID.randomUUID();
        UUID selection = seed(actor, now());
        String auth = token(actor, Role.ADMIN, Set.of(PERMISSION));

        mvc.perform(confirm(selection, "delete").header("Authorization", auth))
                .andExpect(status().isBadRequest());
        assertThat(statusOf(selection)).isEqualTo("PREPARED");

        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(confirm(selection, "DELETE").header("Authorization", auth))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.status").value("RUNNING"))
                    .andExpect(jsonPath("$.confirmedAt").exists());
        }
        entities.flush();
        assertThat(jdbc.queryForObject("""
                select count(*) from audit_entries
                where action = 'CUSTOMER_CLEANUP_CONFIRMED'
                  and target_id = ? and actor_id = ?
                  and detail ->> 'selectedCount' = '2'
                """, Long.class, selection.toString(), actor)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select count(*) from customer_cleanup_items
                where selection_id = ? and status = 'PENDING'
                """, Long.class, selection)).isEqualTo(2);
    }

    @Test
    void showsExpiredSelectionsButRejectsConfirmation() throws Exception {
        UUID actor = UUID.randomUUID();
        UUID selection = seed(actor, now().minus(25, ChronoUnit.HOURS));
        String auth = token(actor, Role.ADMIN, Set.of(PERMISSION));
        mvc.perform(get(PATH + selection).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expired").value(true));
        mvc.perform(confirm(selection, "DELETE").header("Authorization", auth))
                .andExpect(status().isGone());
        assertThat(statusOf(selection)).isEqualTo("PREPARED");
    }

    @Test
    void requiresPermissionAndCsrf() throws Exception {
        UUID actor = UUID.randomUUID();
        UUID selection = seed(actor, now());
        mvc.perform(get(PATH + selection)).andExpect(status().isUnauthorized());
        mvc.perform(confirm(selection, "DELETE")).andExpect(status().isUnauthorized());

        for (String auth : List.of(
                token(actor, Role.ADMIN, Set.of()),
                token(actor, Role.CUSTOMER, Set.of(PERMISSION)))) {
            mvc.perform(get(PATH + selection).header("Authorization", auth))
                    .andExpect(status().isForbidden());
            mvc.perform(confirm(selection, "DELETE").header("Authorization", auth))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(PATH + selection + "/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmation\":\"DELETE\"}")
                        .header("Authorization",
                                token(actor, Role.ADMIN, Set.of(PERMISSION))))
                .andExpect(status().isForbidden());
        assertThat(statusOf(selection)).isEqualTo("PREPARED");
    }

    private UUID seed(UUID actor, Instant preparedAt) {
        UUID id = UUID.randomUUID();
        selections.create(id, actor,
                new CleanupWindow(preparedAt.minusSeconds(60), 168, 24),
                preparedAt, List.of(UUID.randomUUID(), UUID.randomUUID()));
        return id;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private String statusOf(UUID selection) {
        return jdbc.queryForObject(
                "select status from customer_cleanup_selections where id = ?",
                String.class, selection);
    }

    private MockHttpServletRequestBuilder confirm(UUID selection, String text) {
        return post(PATH + selection + "/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmation\":\"" + text + "\"}")
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private String token(UUID actor, Role role, Set<String> permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(actor,
                new Email("cleanup-admin@example.invalid"), "Cleanup admin",
                role, null, false), permissions);
    }
}
