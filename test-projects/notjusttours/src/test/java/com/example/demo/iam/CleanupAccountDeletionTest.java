package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.iam.internal.application.cleanup.CleanupProtectionChecks;
import com.example.demo.iam.internal.application.cleanup.DeleteSelectedCleanupAccount;
import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupAccountRepository;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.iam.internal.queries.cleanup.CleanupCandidateRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class CleanupAccountDeletionTest {

    @Autowired DeleteSelectedCleanupAccount deletion;
    @Autowired CleanupSelectionRepository selections;
    @Autowired CleanupAccountRepository accounts;
    @Autowired CleanupCandidateRepository candidates;
    @Autowired CleanupProtectionChecks protections;
    @Autowired CleanupAccountDeletionAudit audit;
    @Autowired List<UnverifiedAccountCleanupParticipant> participants;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;

    private final UUID actor = UUID.randomUUID();
    private final UUID selection = UUID.randomUUID();
    private final UUID account = UUID.randomUUID();

    @Test
    void deletesOnlySignupDataAndKeepsEvidenceWithOneAuditedIdempotentOutcome() {
        seed(true);
        UUID attempt = UUID.randomUUID();
        jdbc.update("""
                insert into registration_attempts
                    (id, occurred_at, duration_ms, http_status, outcome, user_id, verification_required)
                values (?, current_timestamp, 1, 201, 'CREATED', ?, true)
                """, attempt, account);
        jdbc.update("""
                insert into registration_attempt_details
                    (attempt_id, capture_id, captured_at, user_agent, accept_language)
                values (?, ?, current_timestamp, 'cleanup-test', 'en')
                """, attempt, UUID.randomUUID());

        var result = deletion.delete(actor, selection, account);
        assertThat(result.status()).isEqualTo("DELETED");
        assertThat(result.reasonCode()).isNull();
        assertThat(deletion.delete(actor, selection, account)).isEqualTo(result);
        assertSignupRows(0);
        assertThat(jdbc.queryForObject("""
                select removed_at is not null from iam_account_lifecycle where account_id = ?
                """, Boolean.class, account)).isTrue();
        assertThat(count("registration_attempts", "user_id")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from registration_attempt_details where attempt_id = ?",
                Long.class, attempt)).isEqualTo(1);
        assertThat(auditCount()).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select actor_id = ? and target_type = 'CUSTOMER'
                       and detail = jsonb_build_object('selectionId', cast(? as text))
                from audit_entries where action = 'UNVERIFIED_CUSTOMER_DELETED' and target_id = ?
                """, Boolean.class, actor, selection.toString(), account.toString())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "DEACTIVATED", "SUSPENDED", "DELETED", "ADMIN", "SUPPLIER",
            "GOOGLE", "LINKED_GOOGLE", "RECENT", "OLD", "MISSING_PROFILE", "NULL_CREATED", "SUPPLIER_LINK"})
    void skipsAccountsWhoseIdentityOrAgeChangedAfterSelection(String change) {
        seed(true);
        switch (change) {
            case "ADMIN", "SUPPLIER" -> jdbc.update("update users set role = ? where id = ?", change, account);
            case "GOOGLE" -> jdbc.update("update users set signup_source = 'GOOGLE' where id = ?", account);
            case "LINKED_GOOGLE" -> jdbc.update(
                    "update user_credentials set signup_source = 'GOOGLE' where user_id = ?", account);
            case "RECENT" -> jdbc.update(
                    "update customer_profiles set created_at = current_timestamp where user_id = ?", account);
            case "OLD" -> jdbc.update("""
                    update customer_profiles set created_at = current_timestamp - interval '200 hours'
                    where user_id = ?
                    """, account);
            case "MISSING_PROFILE" -> jdbc.update("delete from customer_profiles where user_id = ?", account);
            case "NULL_CREATED" -> jdbc.update("update customer_profiles set created_at = null where user_id = ?", account);
            case "SUPPLIER_LINK" -> jdbc.update("update users set supplier_id = ? where id = ?", UUID.randomUUID(), account);
            default -> jdbc.update("update users set state = ? where id = ?", change, account);
        }

        var outcome = deletion.delete(actor, selection, account);
        assertThat(outcome.status()).isEqualTo("SKIPPED");
        assertThat(outcome.reasonCode()).isEqualTo("ACCOUNT_NO_LONGER_ELIGIBLE");
        assertThat(count("users", "id")).isEqualTo(1);
        assertThat(auditCount()).isZero();
    }

    @Test
    void skipsNewBusinessActivity() {
        seed(true);
        favorite();
        var outcome = deletion.delete(actor, selection, account);
        assertThat(outcome.status()).isEqualTo("SKIPPED");
        assertThat(outcome.reasonCode()).isEqualTo("FAVORITES_HISTORY");
        assertSignupRows(1);
        assertThat(auditCount()).isZero();
        assertThat(deletion.delete(actor, selection, account)).isEqualTo(outcome);
    }

    @Test
    void anAlreadyMissingAccountIsSkippedWithoutClaimingCleanupDeletedIt() {
        seed(true);
        transaction().executeWithoutResult(status -> {
            jdbc.update("delete from tokens where user_id = ?", account);
            jdbc.update("delete from user_credentials where user_id = ?", account);
            jdbc.update("delete from customer_profiles where user_id = ?", account);
            jdbc.update("delete from users where id = ?", account);
        });
        assertThat(deletion.delete(actor, selection, account).reasonCode()).isEqualTo("ACCOUNT_MISSING");
        assertThat(auditCount()).isZero();
    }

    @Test
    void requiresTheSelectionOwnerConfirmationAndSelectedAccount() {
        seed(false);
        expectStatus(() -> deletion.delete(UUID.randomUUID(), selection, account), 404);
        expectStatus(() -> deletion.delete(actor, selection, account), 409);
        transaction().executeWithoutResult(status -> selections.markConfirmed(selection, actor, now()));
        expectStatus(() -> deletion.delete(actor, selection, UUID.randomUUID()), 404);
        expectStatus(() -> deletion.delete(actor, UUID.randomUUID(), account), 404);
        assertSignupRows(1);
        assertThat(itemStatus()).isEqualTo("PENDING");
    }

    @Test
    void refusesExpiredSelections() {
        seed(true);
        jdbc.update("""
                update customer_cleanup_selections
                set search_as_of = search_as_of - interval '25 hours',
                    prepared_at = prepared_at - interval '25 hours',
                    expires_at = expires_at - interval '25 hours'
                where id = ?
                """, selection);
        expectStatus(() -> deletion.delete(actor, selection, account), 410);
        assertSignupRows(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"AUDIT", "PARTICIPANT", "CHECK"})
    void failuresRollBackSignupDeletionRemovalMarkerAuditAndOutcome(String phase) {
        seed(true);
        var failure = new IllegalStateException("Simulated cleanup failure");
        CleanupAccountDeletionAudit failingAudit = event -> {
            audit.deleted(event);
            if (phase.equals("AUDIT")) throw failure;
        };
        var testParticipants = new ArrayList<>(participants);
        testParticipants.add(new UnverifiedAccountCleanupParticipant() {
            @Override public String moduleId() { return "zz_test"; }
            @Override public Map<UUID, Set<String>> blockingReasons(Set<UUID> ids) {
                if (phase.equals("CHECK")) throw failure;
                return Map.of(account, Set.of());
            }
            @Override public void deleteSignupData(UUID id) {
                if (phase.equals("PARTICIPANT")) throw failure;
            }
        });
        var worker = new DeleteSelectedCleanupAccount(selections, accounts, candidates,
                new CleanupProtectionChecks(testParticipants), failingAudit, clock);
        assertThatThrownBy(() -> transaction().executeWithoutResult(
                status -> worker.delete(actor, selection, account))).isSameAs(failure);
        assertSignupRows(1);
        assertThat(itemStatus()).isEqualTo("PENDING");
        assertThat(auditCount()).isZero();
        assertThat(jdbc.queryForObject("""
                select removed_at is null from iam_account_lifecycle where account_id = ?
                """, Boolean.class, account)).isTrue();
        // A later retry can complete after a transient failure, with exactly one audit entry.
        assertThat(deletion.delete(actor, selection, account).status()).isEqualTo("DELETED");
        assertThat(auditCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"FAVORITE", "VERIFY"})
    void waitsForEarlierWritersAndRechecksTheirCommittedChanges(String writer) throws Exception {
        seed(true);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = transaction().execute(status -> {
                if (writer.equals("FAVORITE")) favorite();
                else jdbc.update("update users set state = 'ACTIVE' where id = ?", account);
                var future = executor.submit(() -> deletion.delete(actor, selection, account));
                awaitBlockedQuery(writer.equals("FAVORITE")
                        ? "%select removed_at is null from iam_account_lifecycle%"
                        : "%select id from users where id =%for update%");
                return future;
            });
            var outcome = pending.get(8, TimeUnit.SECONDS);
            assertThat(outcome.status()).isEqualTo("SKIPPED");
            assertThat(outcome.reasonCode()).isEqualTo(writer.equals("FAVORITE")
                    ? "FAVORITES_HISTORY" : "ACCOUNT_NO_LONGER_ELIGIBLE");
            assertSignupRows(1);
        }
    }

    @Test
    void concurrentDuplicateRequestsDeleteAndAuditOnlyOnce() throws Exception {
        seed(true);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> deletion.delete(actor, selection, account));
            var second = executor.submit(() -> deletion.delete(actor, selection, account));
            assertThat(first.get(8, TimeUnit.SECONDS)).isEqualTo(second.get(8, TimeUnit.SECONDS));
        }
        assertSignupRows(0);
        assertThat(auditCount()).isEqualTo(1);
    }

    private void seed(boolean confirmed) {
        transaction().executeWithoutResult(status -> {
            jdbc.update("""
                    insert into users (id, email, first_name, failed_logins, role, signup_source, state, version)
                    values (?, ?, 'Cleanup deletion test', 0, 'CUSTOMER', 'EMAIL', 'PENDING_VERIFICATION', 0)
                    """, account, account + "@example.invalid");
            jdbc.update("""
                    insert into customer_profiles (user_id, created_at, version)
                    values (?, current_timestamp - interval '48 hours', 0)
                    """, account);
            jdbc.update("insert into user_credentials (id, user_id, signup_source) values (?, ?, 'EMAIL')",
                    UUID.randomUUID(), account);
            jdbc.update("insert into tokens (id, user_id, type, token_hash) values (?, ?, 'EMAIL_VERIFICATION', ?)",
                    UUID.randomUUID(), account, UUID.randomUUID().toString());
            Instant now = now();
            selections.create(selection, actor, new CleanupWindow(now, 168, 24), now, List.of(account));
            if (confirmed) selections.markConfirmed(selection, actor, now);
        });
    }

    @AfterEach
    void removeFixtures() {
        transaction().executeWithoutResult(status -> {
            jdbc.update("delete from registration_attempts where user_id = ?", account);
            jdbc.update("delete from audit_entries where actor_id = ?", actor);
            jdbc.update("delete from customer_cleanup_selections where id = ?", selection);
            jdbc.update("delete from customer_favorites where user_id = ?", account);
            jdbc.update("delete from tokens where user_id = ?", account);
            jdbc.update("delete from user_credentials where user_id = ?", account);
            jdbc.update("delete from customer_profiles where user_id = ?", account);
            jdbc.update("delete from users where id = ?", account);
            jdbc.update("delete from iam_account_lifecycle where account_id = ?", account);
        });
    }

    private void favorite() {
        jdbc.update("""
                insert into customer_favorites (id, user_id, user_role, excursion_id, liked_at)
                values (?, ?, 'CUSTOMER', 'cleanup-deletion-test', current_timestamp)
                """, UUID.randomUUID(), account);
    }

    private void awaitBlockedQuery(String query) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            // PostgreSQL retains the statistics snapshot inside this writer transaction.
            jdbc.execute("select pg_stat_clear_snapshot()");
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    select exists(select 1 from pg_stat_activity
                    where wait_event_type = 'Lock' and query like ?)
                    """, Boolean.class, query))) return;
            try { Thread.sleep(20); }
            catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
        }
        throw new AssertionError("Cleanup did not wait for the earlier writer");
    }

    private TransactionTemplate transaction() {
        var tx = new TransactionTemplate(transactions);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.setTimeout(10);
        return tx;
    }

    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }
    private String itemStatus() {
        return jdbc.queryForObject("select status from customer_cleanup_items where selection_id = ?",
                String.class, selection);
    }
    private long auditCount() {
        return jdbc.queryForObject("""
                select count(*) from audit_entries where action = 'UNVERIFIED_CUSTOMER_DELETED' and target_id = ?
                """, Long.class, account.toString());
    }
    private long count(String table, String column) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Long.class, account);
    }
    private void assertSignupRows(long count) {
        assertThat(count("users", "id")).isEqualTo(count);
        assertThat(count("customer_profiles", "user_id")).isEqualTo(count);
        assertThat(count("user_credentials", "user_id")).isEqualTo(count);
        assertThat(count("tokens", "user_id")).isEqualTo(count);
    }
    private void expectStatus(Runnable operation, int code) {
        assertThatThrownBy(operation::run).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(code));
    }
}
