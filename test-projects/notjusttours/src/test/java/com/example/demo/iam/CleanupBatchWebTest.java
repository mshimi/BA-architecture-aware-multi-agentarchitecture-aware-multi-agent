package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.iam.internal.application.cleanup.CleanupBatchState;
import com.example.demo.iam.internal.application.cleanup.CleanupProtectionChecks;
import com.example.demo.iam.internal.application.cleanup.DeleteSelectedCleanupAccount;
import com.example.demo.iam.internal.application.cleanup.ProcessCleanupBatch;
import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupAccountRepository;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.iam.internal.queries.cleanup.CleanupCandidateRepository;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
class CleanupBatchWebTest {

    private static final String PATH = "/api/admin/customers/cleanup/selections/";
    private static final Set<String> PERMISSION = Set.of("DELETE_UNVERIFIED_CUSTOMERS");
    @Autowired MockMvc mvc;
    @Autowired TokenService tokens;
    @Autowired CleanupSelectionRepository selections;
    @Autowired CleanupAccountRepository accounts;
    @Autowired CleanupCandidateRepository candidates;
    @Autowired CleanupProtectionChecks protections;
    @Autowired CleanupAccountDeletionAudit audit;
    @Autowired DeleteSelectedCleanupAccount deletion;
    @Autowired CleanupBatchState state;
    @Autowired ProcessCleanupBatch batches;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;

    private final UUID actor = UUID.randomUUID();
    private final UUID selection = UUID.randomUUID();
    private final List<UUID> ids = new ArrayList<>();

    @Test
    void resumesPendingWorkShowsProgressAndRepeatsCompletedRequestsWithoutMoreDeletions() throws Exception {
        seed(3, true, now());
        mvc.perform(batch().param("limit", "1").header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.selectionId").value(selection.toString()))
                .andExpect(jsonPath("$.attempted").value(1))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.progress.pending").value(2))
                .andExpect(jsonPath("$.progress.deleted").value(1));
        mvc.perform(get(PATH + selection).header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.progress.deleted").value(1));
        mvc.perform(batch().header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.attempted").value(2))
                .andExpect(jsonPath("$.progress.deleted").value(3))
                .andExpect(jsonPath("$.progress.pending").value(0))
                .andExpect(jsonPath("$.expired").value(false));
        var completedAt = jdbc.queryForObject("select completed_at from customer_cleanup_selections where id = ?",
                Instant.class, selection);
        mvc.perform(batch().header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attempted").value(0))
                .andExpect(jsonPath("$.progress.deleted").value(3));
        assertThat(jdbc.queryForObject("select completed_at from customer_cleanup_selections where id = ?",
                Instant.class, selection)).isEqualTo(completedAt);
        assertThat(auditCount()).isEqualTo(3);
    }

    @Test
    void enforcesTheDefaultHundredAccountCapAndKeepsTheRestPending() throws Exception {
        seed(101, true, now());
        assertThat(state.pending(actor, selection, 100)).hasSize(100);
        mvc.perform(batch().header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RUNNING"));
        var progress = state.snapshot(actor, selection).progress();
        assertThat(progress.deleted()).isBetween(1L, 100L);
        assertThat(progress.pending()).isEqualTo(101 - progress.deleted());
    }

    @Test
    void rejectsInvalidLimitsBeforeDeletingAnything() throws Exception {
        seed(1, true, now());
        for (String limit : List.of("-1", "0", "101", "oops")) {
            mvc.perform(batch().param("limit", limit).header("Authorization", admin(actor)))
                    .andExpect(status().isBadRequest());
        }
        assertThat(state.snapshot(actor, selection).progress().pending()).isEqualTo(1);
        assertThat(auditCount()).isZero();
    }

    @Test
    void requiresAdminPermissionCsrfOwnershipAndConfirmation() throws Exception {
        seed(1, false, now());
        mvc.perform(batch()).andExpect(status().isUnauthorized());
        mvc.perform(batch().header("Authorization", token(actor, Role.ADMIN, Set.of())))
                .andExpect(status().isForbidden());
        mvc.perform(batch().header("Authorization", token(actor, Role.CUSTOMER, PERMISSION)))
                .andExpect(status().isForbidden());
        mvc.perform(post(PATH + selection + "/batch").header("Authorization", admin(actor)))
                .andExpect(status().isForbidden());
        mvc.perform(batch().header("Authorization", admin(UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mvc.perform(batch().header("Authorization", admin(actor))).andExpect(status().isConflict());
        assertThat(auditCount()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from users where id = ?", Long.class, ids.getFirst()))
                .isEqualTo(1);
    }

    @Test
    void rejectsExpiredSelectionsButTheirSavedProgressRemainsReadable() throws Exception {
        seed(1, true, now().minus(25, ChronoUnit.HOURS));
        mvc.perform(batch().header("Authorization", admin(actor))).andExpect(status().isGone());
        mvc.perform(get(PATH + selection).header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expired").value(true))
                .andExpect(jsonPath("$.progress.pending").value(1));
        assertThat(auditCount()).isZero();
    }

    @Test
    void combinesDeletedAndProtectedOutcomesAndNeverOverwritesThemWithALateFailure() throws Exception {
        seed(3, true, now());
        jdbc.update("update users set state = 'ACTIVE' where id = ?", ids.get(0));
        jdbc.update("""
                insert into customer_favorites (id, user_id, user_role, excursion_id, liked_at)
                values (?, ?, 'CUSTOMER', 'cleanup-batch-test', current_timestamp)
                """, UUID.randomUUID(), ids.get(1));
        mvc.perform(batch().header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.progress.deleted").value(1))
                .andExpect(jsonPath("$.progress.skipped").value(2));
        for (UUID id : ids) state.recordFailure(actor, selection, id);
        var progress = state.snapshot(actor, selection).progress();
        assertThat(progress.deleted()).isEqualTo(1);
        assertThat(progress.skipped()).isEqualTo(2);
        assertThat(progress.failed()).isZero();
        assertThat(auditCount()).isEqualTo(1);
    }

    @Test
    void recordsFailureAfterRollbackContinuesOtherAccountsAndDoesNotAutomaticallyRetryFailures() throws Exception {
        seed(3, true, now());
        UUID failedId = ids.getFirst();
        var failure = new IllegalStateException("Test error that must not be stored in the result");
        var failingDeletion = new DeleteSelectedCleanupAccount(selections, accounts, candidates, protections,
                event -> { audit.deleted(event); throw failure; }, clock);
        var worker = mock(DeleteSelectedCleanupAccount.class);
        when(worker.delete(any(), any(), any())).thenAnswer(call -> {
            UUID accountId = call.getArgument(2);
            return accountId.equals(failedId)
                    ? transaction().execute(status -> failingDeletion.delete(actor, selection, accountId))
                    : deletion.delete(actor, selection, accountId);
        });

        var result = new ProcessCleanupBatch(state, worker).process(actor, selection, 100);
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.progress().deleted()).isEqualTo(2);
        assertThat(result.progress().failed()).isEqualTo(1);
        assertThat(result.progress().pending()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from users where id = ?", Long.class, failedId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select removed_at is null from iam_account_lifecycle where account_id = ?",
                Boolean.class, failedId)).isTrue();
        assertThat(auditCount()).isEqualTo(2);
        mvc.perform(get(PATH + selection).header("Authorization", admin(actor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.items[?(@.status=='FAILED')].reasonCode").value("DELETE_FAILED"));
        mvc.perform(batch().header("Authorization", admin(actor)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attempted").value(0))
                .andExpect(jsonPath("$.progress.failed").value(1));
        assertThat(auditCount()).isEqualTo(2);
    }

    @Test
    void concurrentBatchesShareDurableOutcomesWithoutDuplicateAudits() throws Exception {
        seed(3, true, now());
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> batches.process(actor, selection, 100));
            var second = executor.submit(() -> batches.process(actor, selection, 100));
            assertThat(first.get(15, TimeUnit.SECONDS).progress().pending()).isZero();
            assertThat(second.get(15, TimeUnit.SECONDS).progress().pending()).isZero();
        }
        assertThat(auditCount()).isEqualTo(3);
        assertThat(batches.process(actor, selection, 100).attempted()).isZero();
    }

    private void seed(int count, boolean confirmed, Instant preparedAt) {
        transaction().executeWithoutResult(status -> {
            for (int index = 0; index < count; index++) {
                UUID id = UUID.randomUUID();
                ids.add(id);
                jdbc.update("""
                        insert into users (id, email, first_name, failed_logins, role, signup_source, state, version)
                        values (?, ?, 'Cleanup batch test', 0, 'CUSTOMER', 'EMAIL', 'PENDING_VERIFICATION', 0)
                        """, id, id + "@example.invalid");
                jdbc.update("""
                        insert into customer_profiles (user_id, created_at, version)
                        values (?, current_timestamp - interval '48 hours', 0)
                        """, id);
            }
            selections.create(selection, actor, new CleanupWindow(preparedAt, 168, 24), preparedAt, ids);
            if (confirmed) selections.markConfirmed(selection, actor, preparedAt);
        });
    }

    @AfterEach
    void removeFixtures() {
        transaction().executeWithoutResult(status -> {
            jdbc.update("delete from audit_entries where actor_id = ?", actor);
            jdbc.update("delete from customer_cleanup_selections where id = ?", selection);
            for (UUID id : ids) {
                jdbc.update("delete from customer_favorites where user_id = ?", id);
                jdbc.update("delete from customer_profiles where user_id = ?", id);
                jdbc.update("delete from users where id = ?", id);
                jdbc.update("delete from iam_account_lifecycle where account_id = ?", id);
            }
        });
    }

    private TransactionTemplate transaction() {
        var tx = new TransactionTemplate(transactions);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return tx;
    }
    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }
    private MockHttpServletRequestBuilder batch() {
        return post(PATH + selection + "/batch")
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf")).header("X-XSRF-TOKEN", "test-csrf");
    }
    private String admin(UUID id) { return token(id, Role.ADMIN, PERMISSION); }
    private String token(UUID id, Role role, Set<String> permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(id, new Email("cleanup-batch@example.invalid"),
                "Cleanup batch test", role, null, false), permissions);
    }
    private long auditCount() {
        return jdbc.queryForObject("""
                select count(*) from audit_entries where actor_id = ? and action = 'UNVERIFIED_CUSTOMER_DELETED'
                """, Long.class, actor);
    }
}
