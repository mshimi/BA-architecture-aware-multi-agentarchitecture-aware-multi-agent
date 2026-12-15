package com.example.demo.security.internal.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PostgreSQL owns the allowance across instances. Caffeine caches only denials:
 * caching an allowed result could let multiple instances spend the same allowance.
 * Database failures propagate to the caller; they never become cached decisions.
 */
@Component
class SharedRateLimiter {

    private static final String ACQUIRE = """
            insert into shared_rate_limits as counter
                (policy, subject_hash, request_limit, window_seconds, used, reset_at)
            values (?, ?, ?, ?, 1, statement_timestamp() + ? * interval '1 second')
            on conflict (policy, subject_hash, request_limit, window_seconds)
            do update set
                used = case
                    when counter.reset_at <= statement_timestamp() then 1
                    else least(counter.used + 1, excluded.request_limit::bigint + 1)
                end,
                reset_at = case
                    when counter.reset_at <= statement_timestamp() then excluded.reset_at
                    else counter.reset_at
                end
            returning used <= request_limit as allowed,
                greatest(1, floor(extract(epoch from
                    (reset_at - statement_timestamp())) * 1000))::bigint as remaining_ms
            """;

    private static final String START_COOLDOWN = """
            insert into shared_rate_limits as counter
                (policy, subject_hash, request_limit, window_seconds, used, reset_at)
            values (?, ?, 1, ?, 2, statement_timestamp() + ? * interval '1 second')
            on conflict (policy, subject_hash, request_limit, window_seconds)
            do update set
                used = 2,
                reset_at = case
                    when counter.reset_at <= statement_timestamp() then excluded.reset_at
                    else counter.reset_at
                end
            returning greatest(1, floor(extract(epoch from
                (reset_at - statement_timestamp())) * 1000))::bigint
            """;

    private static final String CHECK_COOLDOWN = """
            select coalesce((
                select greatest(1, floor(extract(epoch from
                    (reset_at - statement_timestamp())) * 1000))::bigint
                from shared_rate_limits
                where policy = ? and subject_hash = ?
                    and request_limit = 1 and window_seconds = ?
                    and used > 1 and reset_at > statement_timestamp()
            ), 0::bigint)
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Ticker ticker;
    private final Cache<Key, Long> deniedUntil;

    @Autowired
    SharedRateLimiter(DataSource dataSource, PlatformTransactionManager manager) {
        this(new JdbcTemplate(dataSource), manager, Ticker.systemTicker());
    }

    SharedRateLimiter(JdbcTemplate jdbc, PlatformTransactionManager manager, Ticker ticker) {
        this.jdbc = jdbc;
        this.ticker = ticker;
        this.transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transactions.setTimeout(2);
        this.deniedUntil = Caffeine.newBuilder()
                .maximumSize(100_000)
                .expireAfterWrite(Duration.ofHours(1))
                .ticker(ticker)
                .recordStats()
                .build();
    }

    Decision acquire(String policy, String subjectHash, int limit, Duration window) {
        Key key = key(policy, subjectHash, limit, window);
        long started = ticker.read();
        Long deadline = deniedUntil.getIfPresent(key);
        if (deadline != null) {
            if (deadline - started > 0) {
                return denied(deadline - started);
            }
            deniedUntil.asMap().remove(key, deadline);
        }

        DbDecision result = Objects.requireNonNull(transactions.execute(status ->
                jdbc.queryForObject(ACQUIRE,
                        (rs, row) -> new DbDecision(
                                rs.getBoolean("allowed"), rs.getLong("remaining_ms")),
                        key.policy(), key.subjectHash(), key.limit(),
                        key.windowSeconds(), key.windowSeconds())));

        if (result.allowed()) {
            return new Decision(true, 0);
        }

        // Start before the database call so network/lock latency cannot extend a denial.
        // Monotonic local time avoids depending on synchronized application clocks.
        long expires = started + result.remainingMillis() * 1_000_000L;
        long remaining = expires - ticker.read();
        if (remaining > 0) {
            deniedUntil.put(key, expires);
        }
        return denied(Math.max(1, remaining));
    }

    Decision checkCooldown(String policy, String subjectHash, Duration window) {
        return cooldown(policy, subjectHash, window, false);
    }

    Decision startCooldown(String policy, String subjectHash, Duration window) {
        return cooldown(policy, subjectHash, window, true);
    }

    private Decision cooldown(String policy, String subjectHash, Duration window,
                              boolean recordFailure) {
        // Keep credential cooldowns separate from ordinary request allowances.
        key(policy, subjectHash, 1, window);
        Key key = key("cooldown." + policy, subjectHash, 1, window);
        long started = ticker.read();
        Long deadline = deniedUntil.getIfPresent(key);
        if (deadline != null) {
            if (deadline - started > 0) {
                return denied(deadline - started);
            }
            deniedUntil.asMap().remove(key, deadline);
        }

        long remainingMillis = Objects.requireNonNull(transactions.execute(status ->
                recordFailure
                        ? jdbc.queryForObject(START_COOLDOWN, Long.class,
                                key.policy(), key.subjectHash(),
                                key.windowSeconds(), key.windowSeconds())
                        : jdbc.queryForObject(CHECK_COOLDOWN, Long.class,
                                key.policy(), key.subjectHash(), key.windowSeconds())));

        if (remainingMillis == 0) {
            // Never cache permission: another instance can block this IP immediately.
            return new Decision(true, 0);
        }

        // Database latency must not extend the fixed cooldown.
        long expires = started + remainingMillis * 1_000_000L;
        long remaining = expires - ticker.read();
        if (remaining > 0) {
            deniedUntil.put(key, expires);
        }
        return denied(Math.max(1, remaining));
    }

    private static Decision denied(long remainingNanos) {
        return new Decision(false, Math.max(1,
                (remainingNanos + 999_999_999L) / 1_000_000_000L));
    }

    private static Key key(String policy, String subjectHash, int limit, Duration window) {
        if (policy == null || !policy.matches("[a-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException("Invalid rate-limit policy");
        }
        if (subjectHash == null || !subjectHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Rate-limit subject must be a hexadecimal HMAC");
        }
        if (limit < 1 || limit > 1_000_000 || window == null
                || window.getNano() != 0 || window.getSeconds() < 1
                || window.getSeconds() > 86_400) {
            throw new IllegalArgumentException("Invalid rate-limit allowance or window");
        }
        return new Key(policy, subjectHash, limit, (int) window.getSeconds());
    }

    int removeExpiredCounters() {
        return Objects.requireNonNull(transactions.execute(status -> jdbc.update("""
                delete from shared_rate_limits where ctid in (
                    select ctid from shared_rate_limits
                    where reset_at < statement_timestamp() - interval '1 day'
                    order by reset_at
                    limit 10000
                    for update skip locked
                )
                """)));
    }

    record Decision(boolean allowed, long retryAfterSeconds) {}

    private record Key(String policy, String subjectHash, int limit, int windowSeconds) {}

    private record DbDecision(boolean allowed, long remainingMillis) {}
}
