package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

class SharedRateLimiterTest {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final DriverManagerDataSource DATA_SOURCE = new DriverManagerDataSource(
            "jdbc:tc:postgresql:17-alpine:///shared_rate_limits?TC_DAEMON=true");
    private static final DataSourceTransactionManager TRANSACTIONS =
            new DataSourceTransactionManager(DATA_SOURCE);

    @BeforeAll
    static void createSchema() {
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V35__shared_rate_limits.sql")).execute(DATA_SOURCE);
    }

    private static String subject() {
        return UUID.randomUUID().toString().replace("-", "").repeat(2);
    }

    private static SharedRateLimiter instance() {
        return new SharedRateLimiter(DATA_SOURCE, TRANSACTIONS);
    }

    @Test
    void concurrentInstancesShareOneAllowance() throws Exception {
        var first = instance();
        var second = instance();
        String subject = subject();
        var requests = new ArrayList<Callable<Boolean>>();
        for (int i = 0; i < 40; i++) {
            var limiter = i % 2 == 0 ? first : second;
            requests.add(() -> limiter.acquire("public.read", subject, 10, WINDOW).allowed());
        }
        try (var executor = Executors.newFixedThreadPool(8)) {
            int allowed = 0;
            for (var result : executor.invokeAll(requests)) {
                if (result.get()) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(10);
        }
        assertThat(instance().acquire("public.read", subject, 10, WINDOW).allowed()).isFalse();
    }

    @Test
    void repeatedDenialsUseCaffeineAndExpire() {
        var jdbc = spy(new JdbcTemplate(DATA_SOURCE));
        var time = new AtomicLong();
        var limiter = new SharedRateLimiter(jdbc, TRANSACTIONS, time::get);
        String subject = subject();
        assertThat(limiter.acquire("public.read", subject, 1, WINDOW).allowed()).isTrue();
        assertThat(limiter.acquire("public.read", subject, 1, WINDOW).allowed()).isFalse();
        clearInvocations(jdbc);
        var cached = limiter.acquire("public.read", subject, 1, WINDOW);
        assertThat(cached.allowed()).isFalse();
        assertThat(cached.retryAfterSeconds()).isBetween(1L, 60L);
        verifyNoInteractions(jdbc);

        new JdbcTemplate(DATA_SOURCE).update("""
                update shared_rate_limits
                set reset_at = statement_timestamp() - interval '1 second'
                where subject_hash = ?
                """, subject);
        time.addAndGet(WINDOW.toNanos());
        assertThat(limiter.acquire("public.read", subject, 1, WINDOW).allowed()).isTrue();
    }

    @Test
    void policiesSubjectsAndChangedAllowancesHaveIndependentBudgets() {
        var limiter = instance();
        String subject = subject();
        limiter.acquire("public.read", subject, 1, WINDOW);
        assertThat(limiter.acquire("public.read", subject, 1, WINDOW).allowed()).isFalse();
        assertThat(limiter.acquire("public.write", subject, 1, WINDOW).allowed()).isTrue();
        assertThat(limiter.acquire("public.read", subject(), 1, WINDOW).allowed()).isTrue();
        assertThat(limiter.acquire("public.read", subject, 2, WINDOW).allowed()).isTrue();
    }

    @Test
    void businessRollbackDoesNotRefundTheRequest() {
        String subject = subject();
        assertThatThrownBy(() -> new TransactionTemplate(TRANSACTIONS)
                .executeWithoutResult(status -> {
                    instance().acquire("customer.write", subject, 1, WINDOW);
                    throw new IllegalStateException("Business operation failed");
                })).isInstanceOf(IllegalStateException.class);
        assertThat(instance().acquire("customer.write", subject, 1, WINDOW).allowed()).isFalse();
    }

    @Test
    void firstCredentialFailureBlocksAcrossInstancesWithSeparateScopes() {
        var first = instance();
        var second = instance();
        var window = Duration.ofMinutes(5);
        String subject = subject();

        assertThat(second.checkCooldown("stripe", subject, window).allowed()).isTrue();
        assertThat(second.checkCooldown("stripe", subject, window).allowed()).isTrue();
        assertThat(new JdbcTemplate(DATA_SOURCE).queryForObject(
                "select count(*) from shared_rate_limits where subject_hash = ?",
                Long.class, subject)).isZero();

        assertThat(first.startCooldown("stripe", subject, window).allowed()).isFalse();
        assertThat(second.checkCooldown("stripe", subject, window).allowed()).isFalse();
        assertThat(second.checkCooldown("stripe", subject(), window).allowed()).isTrue();
        assertThat(second.checkCooldown("gyg", subject, window).allowed()).isTrue();

        first.startCooldown("gyg", subject, window);
        assertThat(second.checkCooldown("gyg", subject, window).allowed()).isFalse();
        assertThat(second.checkCooldown("gyg-test", subject, window).allowed()).isTrue();
        assertThat(second.acquire("stripe", subject, 1, window).allowed()).isTrue();
    }

    @Test
    void concurrentCredentialFailuresDoNotExtendAnActiveCooldown() throws Exception {
        var window = Duration.ofMinutes(5);
        String subject = subject();
        instance().startCooldown("stripe", subject, window);
        var jdbc = new JdbcTemplate(DATA_SOURCE);
        // Give the existing block an unmistakably earlier deadline.
        jdbc.update("""
                update shared_rate_limits
                set reset_at = statement_timestamp() + interval '2 minutes'
                where subject_hash = ?
                """, subject);
        var deadline = jdbc.queryForObject(
                "select reset_at from shared_rate_limits where subject_hash = ?",
                java.sql.Timestamp.class, subject);

        var requests = new ArrayList<Callable<Boolean>>();
        for (int i = 0; i < 12; i++) {
            requests.add(() -> instance()
                    .startCooldown("stripe", subject, window).allowed());
        }
        try (var executor = Executors.newFixedThreadPool(4)) {
            for (var result : executor.invokeAll(requests)) {
                assertThat(result.get()).isFalse();
            }
        }
        assertThat(jdbc.queryForObject(
                "select reset_at from shared_rate_limits where subject_hash = ?",
                java.sql.Timestamp.class, subject)).isEqualTo(deadline);
    }

    @Test
    void cooldownUsesCaffeineAndAllowsRequestsAfterExpiry() {
        var jdbc = spy(new JdbcTemplate(DATA_SOURCE));
        var time = new AtomicLong();
        var limiter = new SharedRateLimiter(jdbc, TRANSACTIONS, time::get);
        var window = Duration.ofMinutes(5);
        String subject = subject();
        limiter.startCooldown("stripe", subject, window);
        clearInvocations(jdbc);

        var cached = limiter.checkCooldown("stripe", subject, window);
        assertThat(cached.allowed()).isFalse();
        assertThat(cached.retryAfterSeconds()).isBetween(1L, 300L);
        assertThat(limiter.startCooldown("stripe", subject, window).allowed()).isFalse();
        verifyNoInteractions(jdbc);

        new JdbcTemplate(DATA_SOURCE).update("""
                update shared_rate_limits
                set reset_at = statement_timestamp() - interval '1 second'
                where subject_hash = ?
                """, subject);
        time.addAndGet(window.toNanos());
        assertThat(limiter.checkCooldown("stripe", subject, window).allowed()).isTrue();
        assertThat(limiter.startCooldown("stripe", subject, window).allowed()).isFalse();
        assertThat(instance().checkCooldown("stripe", subject, window).allowed()).isFalse();
    }

    @Test
    void businessRollbackDoesNotRemoveCredentialCooldown() {
        String subject = subject();
        var window = Duration.ofMinutes(5);
        assertThatThrownBy(() -> new TransactionTemplate(TRANSACTIONS)
                .executeWithoutResult(status -> {
                    instance().startCooldown("gyg", subject, window);
                    throw new IllegalStateException("Business operation failed");
                })).isInstanceOf(IllegalStateException.class);
        assertThat(instance().checkCooldown("gyg", subject, window).allowed()).isFalse();
    }

    @Test
    void cleanupPreservesActiveAndRecentlyExpiredCounters() {
        var jdbc = new JdbcTemplate(DATA_SOURCE);
        String subject = subject();
        for (String age : new String[]{"-2 days", "-1 hour", "1 hour"}) {
            jdbc.update("""
                    insert into shared_rate_limits
                        (policy, subject_hash, request_limit, window_seconds, used, reset_at)
                    values (?, ?, 10, 60, 1, statement_timestamp() + ?::interval)
                    """, "cleanup-" + age.replace(" ", "").replace("-", "minus"),
                    subject, age);
        }

        var limiter = instance();
        limiter.removeExpiredCounters();
        limiter.removeExpiredCounters();

        assertThat(jdbc.queryForList("""
                select policy from shared_rate_limits
                where subject_hash = ? order by policy
                """, String.class, subject))
                .containsExactly("cleanup-1hour", "cleanup-minus1hour");
    }
}
