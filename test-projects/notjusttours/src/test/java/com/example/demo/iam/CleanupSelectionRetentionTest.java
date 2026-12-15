package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;

import com.example.demo.iam.internal.application.cleanup.CleanupSelectionRetentionHandler;
import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.shared.cron.CronJob;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class CleanupSelectionRetentionTest {

    @Autowired CleanupSelectionRetention retention;
    @Autowired CleanupSelectionRepository selections;
    @Autowired CleanupAccountDeletionAudit audit;
    @Autowired List<CronJob> jobs;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired Clock clock;

    private final List<Fixture> fixtures = new ArrayList<>();

    @ParameterizedTest
    @ValueSource(strings = {"PREPARED", "RUNNING", "COMPLETED"})
    void removesExpiredSelectionsInEveryStateButKeepsUnexpiredOnes(String state) {
        Fixture expired = seed(now().minusSeconds(1), state, 2);
        Fixture live = seed(now().plusSeconds(3600), state, 2);

        assertThat(retention.removeExpiredBatch()).isEqualTo(3);
        assertThat(headerCount(expired)).isZero();
        assertThat(itemCount(expired)).isZero();
        assertThat(headerCount(live)).isEqualTo(1);
        assertThat(itemCount(live)).isEqualTo(2);
        assertThat(retention.removeExpiredBatch()).isZero();
    }

    @Test
    void includesTheExactExpiryBoundaryAndKeepsTheFollowingMicrosecond() {
        Instant boundary = now();
        Fixture expired = seed(boundary, "PREPARED", 1);
        Fixture live = seed(boundary.plus(1, ChronoUnit.MICROS), "PREPARED", 1);
        var handler = new CleanupSelectionRetentionHandler(jdbc, Clock.fixed(boundary, ZoneOffset.UTC));

        assertThat(transaction().<Integer>execute(status -> handler.removeExpiredBatch())).isEqualTo(2);
        assertThat(headerCount(expired)).isZero();
        assertThat(headerCount(live)).isEqualTo(1);
        assertThat(transaction().<Integer>execute(status -> handler.removeExpiredBatch())).isZero();
    }

    @Test
    void drainsLargeSelectionsInBoundedTransactionsBeforeRemovingTheHeader() {
        Fixture expired = seed(now().minusSeconds(1), "RUNNING", 1501);
        assertThat(retention.removeExpiredBatch()).isEqualTo(1000);
        assertThat(headerCount(expired)).isEqualTo(1);
        assertThat(itemCount(expired)).isEqualTo(501);
        assertThat(retention.removeExpiredBatch()).isEqualTo(502);
        assertThat(headerCount(expired)).isZero();
        assertThat(itemCount(expired)).isZero();
        assertThat(retention.removeExpiredBatch()).isZero();
    }

    @Test
    void theExistingEvidenceJobDrainsSelectionsEvenWhenNoEvidenceIsExpired() {
        Fixture expired = seed(now().minusSeconds(1), "PREPARED", 2501);
        CronJob existingJob = jobs.stream().filter(job -> job.name().equals("registration-evidence-cleanup"))
                .findFirst().orElseThrow();
        existingJob.run();
        assertThat(headerCount(expired)).isZero();
        assertThat(itemCount(expired)).isZero();
    }

    @Test
    void skipsAnInFlightRequestWithoutBlockingOtherExpiredSelections() throws Exception {
        Fixture locked = seed(now().minusSeconds(2), "RUNNING", 1);
        Fixture other = seed(now().minusSeconds(1), "PREPARED", 1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            transaction().executeWithoutResult(status -> {
                jdbc.queryForObject("select id from customer_cleanup_selections where id = ? for update",
                        UUID.class, locked.id());
                try {
                    assertThat(executor.submit(retention::removeExpiredBatch).get(5, TimeUnit.SECONDS)).isEqualTo(2);
                    assertThat(executor.submit(retention::removeExpiredBatch).get(5, TimeUnit.SECONDS)).isZero();
                } catch (Exception failed) {
                    throw new AssertionError("Retention blocked on an active cleanup request", failed);
                }
                assertThat(headerCount(locked)).isEqualTo(1);
                assertThat(itemCount(locked)).isEqualTo(1);
                assertThat(headerCount(other)).isZero();
            });
        }
        assertThat(retention.removeExpiredBatch()).isEqualTo(2);
        assertThat(headerCount(locked)).isZero();
    }

    @Test
    void concurrentRetentionCallsDoNotDoubleProcessSelections() throws Exception {
        Fixture first = seed(now().minusSeconds(2), "RUNNING", 1);
        Fixture second = seed(now().minusSeconds(1), "COMPLETED", 1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(retention::removeExpiredBatch);
            var b = executor.submit(retention::removeExpiredBatch);
            assertThat(a.get(5, TimeUnit.SECONDS) + b.get(5, TimeUnit.SECONDS)).isEqualTo(4);
        }
        assertThat(headerCount(first)).isZero();
        assertThat(headerCount(second)).isZero();
    }

    @Test
    void aHeaderDeletionFailureRollsBackTheItemDeletionToo() {
        Fixture expired = seed(now().minusSeconds(1), "PREPARED", 1);
        JdbcTemplate failingJdbc = spy(jdbc);
        var failure = new IllegalStateException("Simulated header deletion failure");
        doThrow(failure).when(failingJdbc).update(contains("delete from customer_cleanup_selections"), eq(expired.id()));
        var handler = new CleanupSelectionRetentionHandler(failingJdbc, clock);

        assertThatThrownBy(() -> transaction().execute(status -> handler.removeExpiredBatch())).isSameAs(failure);
        assertThat(headerCount(expired)).isEqualTo(1);
        assertThat(itemCount(expired)).isEqualTo(1);
        assertThat(retention.removeExpiredBatch()).isEqualTo(2);
    }

    @Test
    void keepsAccountDataAuditEvidenceAndPermanentRemovalMarkers() {
        Fixture expired = seed(now().minusSeconds(1), "RUNNING", 2);
        UUID live = expired.accounts().getFirst();
        UUID removed = expired.accounts().getLast();
        UUID attempt = UUID.randomUUID();
        try {
            transaction().executeWithoutResult(status -> {
                jdbc.update("""
                        insert into users (id, email, first_name, failed_logins, role, signup_source, state, version)
                        values (?, ?, 'Retention test', 0, 'CUSTOMER', 'EMAIL', 'PENDING_VERIFICATION', 0)
                        """, live, live + "@example.invalid");
                jdbc.update("insert into iam_account_lifecycle (account_id, removed_at) values (?, current_timestamp)", removed);
                audit.deleted(new CleanupAccountDeletionAudit.Deletion(expired.id(), expired.actor(), removed, now()));
                jdbc.update("""
                        insert into registration_attempts (id, occurred_at, duration_ms, http_status, outcome, user_id)
                        values (?, current_timestamp, 1, 201, 'CREATED', ?)
                        """, attempt, removed);
                jdbc.update("""
                        insert into registration_attempt_details
                            (attempt_id, capture_id, captured_at, user_agent, accept_language)
                        values (?, ?, current_timestamp, 'retention-test', 'en')
                        """, attempt, UUID.randomUUID());
            });
            assertThat(retention.removeExpiredBatch()).isEqualTo(3);
            assertThat(jdbc.queryForObject("select count(*) from users where id = ?", Long.class, live)).isEqualTo(1);
            assertThat(jdbc.queryForObject("select removed_at is not null from iam_account_lifecycle where account_id = ?",
                    Boolean.class, removed)).isTrue();
            assertThat(jdbc.queryForObject("select count(*) from audit_entries where actor_id = ?",
                    Long.class, expired.actor())).isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from registration_attempts where id = ?", Long.class, attempt))
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from registration_attempt_details where attempt_id = ?",
                    Long.class, attempt)).isEqualTo(1);
        } finally {
            transaction().executeWithoutResult(status -> {
                jdbc.update("delete from registration_attempts where id = ?", attempt);
                jdbc.update("delete from audit_entries where actor_id = ?", expired.actor());
                jdbc.update("delete from users where id = ?", live);
                jdbc.update("delete from iam_account_lifecycle where account_id in (?, ?)", live, removed);
            });
        }
    }

    private Fixture seed(Instant expiresAt, String state, int count) {
        var fixture = new Fixture(UUID.randomUUID(), UUID.randomUUID(),
                IntStream.range(0, count).mapToObj(index -> UUID.randomUUID()).toList());
        fixtures.add(fixture);
        transaction().executeWithoutResult(status -> {
            Instant preparedAt = expiresAt.minus(24, ChronoUnit.HOURS);
            selections.create(fixture.id(), fixture.actor(), new CleanupWindow(preparedAt, 168, 24),
                    preparedAt, fixture.accounts().subList(0, Math.min(count, 1000)));
            for (int offset = 1000; offset < count; offset += 1000) {
                selections.append(fixture.id(), fixture.actor(),
                        fixture.accounts().subList(offset, Math.min(count, offset + 1000)));
            }
            if (!state.equals("PREPARED")) selections.markConfirmed(fixture.id(), fixture.actor(), preparedAt);
            if (state.equals("COMPLETED")) {
                jdbc.update("""
                        update customer_cleanup_items set status = 'DELETED', processed_at = current_timestamp
                        where selection_id = ?
                        """, fixture.id());
                jdbc.update("""
                        update customer_cleanup_selections set status = 'COMPLETED', completed_at = current_timestamp
                        where id = ?
                        """, fixture.id());
            }
        });
        return fixture;
    }

    @AfterEach
    void removeFixtures() {
        for (Fixture fixture : fixtures) {
            jdbc.update("delete from customer_cleanup_selections where id = ?", fixture.id());
        }
    }

    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }
    private TransactionTemplate transaction() { return new TransactionTemplate(transactions); }
    private long headerCount(Fixture fixture) {
        return jdbc.queryForObject("select count(*) from customer_cleanup_selections where id = ?", Long.class, fixture.id());
    }
    private long itemCount(Fixture fixture) {
        return jdbc.queryForObject("select count(*) from customer_cleanup_items where selection_id = ?", Long.class, fixture.id());
    }
    private record Fixture(UUID id, UUID actor, List<UUID> accounts) {}
}
