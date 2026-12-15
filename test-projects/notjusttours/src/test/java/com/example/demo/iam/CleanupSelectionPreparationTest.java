package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.iam.internal.application.cleanup.CleanupProtectionChecks;
import com.example.demo.iam.internal.application.cleanup.PrepareCleanupSelection;
import com.example.demo.iam.internal.application.cleanup.PrepareCleanupSelection.Mode;
import com.example.demo.iam.internal.application.cleanup.PrepareCleanupSelection.Request;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.iam.internal.queries.cleanup.CleanupCandidateRepository;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CleanupSelectionPreparationTest {

    private static final String PATH = "/api/admin/customers/cleanup/selections";
    private static final String PERMISSION = "DELETE_UNVERIFIED_CUSTOMERS";

    @Autowired PrepareCleanupSelection prepare;
    @Autowired CleanupCandidateRepository candidates;
    @Autowired CleanupSelectionRepository selections;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;
    @Autowired MockMvc mvc;
    @Autowired TokenService tokens;

    @Test
    void savesOnlyEligibleSelectedIdsAndBindsTheAuthenticatedAdmin() throws Exception {
        Instant asOf = anchor();
        UUID actor = UUID.randomUUID();
        UUID eligible = seed(asOf);
        UUID protectedAccount = seed(asOf);
        UUID unselected = seed(asOf);
        protect(protectedAccount);

        mvc.perform(request(body(asOf, Mode.SELECTED,
                        Set.of(eligible, protectedAccount), Set.of()))
                        .header("Authorization", token(actor, Role.ADMIN, Set.of(PERMISSION))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.selectedCount").value(1))
                .andExpect(jsonPath("$.skippedCount").value(1))
                .andExpect(jsonPath("$.expiresAt").exists());

        UUID selection = jdbc.queryForObject(
                "select id from customer_cleanup_selections where actor_id = ?",
                UUID.class, actor);
        assertThat(items(selection)).containsExactly(eligible);
        assertThat(jdbc.queryForObject("""
                select status = 'PREPARED'
                    and confirmed_at is null
                    and expires_at = prepared_at + interval '24 hours'
                from customer_cleanup_selections where id = ?
                """, Boolean.class, selection)).isTrue();
        for (UUID id : Set.of(eligible, protectedAccount, unselected)) {
            assertThat(jdbc.queryForObject(
                    "select count(*) from users where id = ?", Long.class, id)).isEqualTo(1);
        }
    }

    @Test
    void allMatchingSpansChunksAndKeepsAnExactSnapshot() {
        Instant asOf = anchor();
        List<UUID> eligible = new ArrayList<>();
        for (int index = 0; index < 1001; index++) eligible.add(seed(asOf));
        UUID excluded = seed(asOf);
        UUID protectedAccount = seed(asOf);
        protect(protectedAccount);
        var result = prepare.prepare(UUID.randomUUID(),
                new Request(asOf, 2, 1, Mode.ALL_MATCHING, Set.of(), Set.of(excluded)));

        assertThat(result.selectedCount()).isEqualTo(1001);
        assertThat(result.skippedCount()).isEqualTo(1);
        assertThat(items(result.id())).containsExactlyInAnyOrderElementsOf(eligible);
        UUID laterAccount = seed(asOf);
        assertThat(items(result.id())).doesNotContain(laterAccount, excluded, protectedAccount);
        assertThat(jdbc.queryForObject("""
                select selected_count from customer_cleanup_selections where id = ?
                """, Long.class, result.id())).isEqualTo(1001);
    }

    @Test
    void rejectsAnExplicitAccountThatNoLongerMatches() {
        Instant asOf = anchor();
        UUID actor = UUID.randomUUID();
        UUID account = seed(asOf);
        jdbc.update("update users set state = 'ACTIVE' where id = ?", account);
        assertThatThrownBy(() -> prepare.prepare(actor,
                new Request(asOf, 2, 1, Mode.SELECTED, Set.of(account), Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no longer match");
        assertThat(selectionCount(actor)).isZero();
    }

    @Test
    void doesNotCreateAnEmptySelection() {
        Instant asOf = anchor();
        UUID actor = UUID.randomUUID();
        UUID account = seed(asOf);
        protect(account);
        assertThatThrownBy(() -> prepare.prepare(actor,
                new Request(asOf, 2, 1, Mode.SELECTED, Set.of(account), Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No eligible accounts");
        assertThat(selectionCount(actor)).isZero();
    }

    @Test
    void requiresPermissionAndCsrf() throws Exception {
        String body = body(anchor(), Mode.SELECTED, Set.of(UUID.randomUUID()), Set.of());
        UUID actor = UUID.randomUUID();
        mvc.perform(request(body)).andExpect(status().isUnauthorized());
        mvc.perform(request(body).header("Authorization", token(actor, Role.ADMIN, Set.of())))
                .andExpect(status().isForbidden());
        mvc.perform(request(body).header("Authorization",
                        token(actor, Role.CUSTOMER, Set.of(PERMISSION))))
                .andExpect(status().isForbidden());
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", token(actor, Role.ADMIN, Set.of(PERMISSION))))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackEarlierChunksIfALaterProtectionCheckFails() {
        UUID actor = UUID.randomUUID();
        Instant asOf = anchor();
        var failure = new IllegalStateException("Protection lookup unavailable");
        var brokenChecks = mock(CleanupProtectionChecks.class);
        var calls = new AtomicInteger();
        when(brokenChecks.blockingReasons(anySet())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 2) {
                assertThat(selectionCount(actor)).isEqualTo(1);
                throw failure;
            }
            Set<UUID> ids = invocation.getArgument(0);
            Map<UUID, Set<String>> result = new HashMap<>();
            ids.forEach(id -> result.put(id, Set.of()));
            return result;
        });
        var service = new PrepareCleanupSelection(candidates, brokenChecks, selections, clock);
        var transaction = new TransactionTemplate(transactions);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            for (int index = 0; index < 1001; index++) seed(asOf);
            service.prepare(actor,
                    new Request(asOf, 2, 1, Mode.ALL_MATCHING, Set.of(), Set.of()));
        })).isSameAs(failure);
        assertThat(calls.get()).isEqualTo(2);
        assertThat(selectionCount(actor)).isZero();
    }

    private Instant anchor() {
        return clock.instant().minusSeconds(60).truncatedTo(ChronoUnit.MICROS);
    }

    private UUID seed(Instant asOf) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Cleanup test', 0, 'CUSTOMER', 'EMAIL',
                        'PENDING_VERIFICATION', 0)
                """, id, id + "@example.invalid");
        jdbc.update("""
                insert into customer_profiles (user_id, created_at, version)
                values (?, ?, 0)
                """, id, OffsetDateTime.ofInstant(asOf.minusSeconds(5400), ZoneOffset.UTC));
        return id;
    }

    private void protect(UUID id) {
        jdbc.update("""
                insert into customer_favorites
                    (id, user_id, user_role, excursion_id, liked_at)
                values (?, ?, 'CUSTOMER', 'cleanup-test', current_timestamp)
                """, UUID.randomUUID(), id);
    }

    private List<UUID> items(UUID selection) {
        return jdbc.query("""
                select account_id from customer_cleanup_items where selection_id = ?
                """, (rs, index) -> rs.getObject("account_id", UUID.class), selection);
    }

    private long selectionCount(UUID actor) {
        return jdbc.queryForObject("""
                select count(*) from customer_cleanup_selections where actor_id = ?
                """, Long.class, actor);
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post(PATH).contentType(MediaType.APPLICATION_JSON).content(body)
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private String token(UUID actor, Role role, Set<String> permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(actor,
                new Email("cleanup-admin@example.invalid"), "Cleanup admin",
                role, null, false), permissions);
    }

    private String body(Instant asOf, Mode mode, Set<UUID> selected, Set<UUID> excluded) {
        return """
                {"asOf":"%s","createdWithinHours":2,"minimumAgeHours":1,
                 "mode":"%s","selectedIds":%s,"excludedIds":%s}
                """.formatted(asOf, mode, idsJson(selected), idsJson(excluded));
    }

    private String idsJson(Set<UUID> ids) {
        return ids.stream().map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }
}
