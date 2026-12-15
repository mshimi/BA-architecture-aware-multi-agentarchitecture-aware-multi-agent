package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Explicit admin cleanup only; never scheduled, never touches another module's audit data. */
@Service
class GygAuditCleanup {
    private static final String WHERE = "environment=? and occurred_at>=? and occurred_at<?";
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    GygAuditCleanup(JdbcTemplate jdbc, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        transaction = new TransactionTemplate(manager);
        transaction.setTimeout(30);
    }

    record Range(ChannelEnvironment environment, LocalDate from, LocalDate till) {
        Range {
            if (environment == null || from == null || till == null || till.isBefore(from)
                    || from.getYear() < 2000 || till.getYear() > 9998)
                throw new IllegalArgumentException("An environment and valid inclusive UTC dates from and till are required");
        }
        Object[] args() { return new Object[]{environment.name(), Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC)),
                Timestamp.from(till.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC))}; }
    }
    record Preview(Range range, long count) {}
    record Deleted(UUID operationId, Range range, long deletedCount) {}
    static final class Changed extends RuntimeException {
        Changed() { super("The matching count changed. Preview the date range again before clearing it."); }
    }

    Preview preview(Range range) {
        return new Preview(range, jdbc.queryForObject("select count(*) from gyg_request_audit where " + WHERE, Long.class, range.args()));
    }

    Deleted clear(Range range, long expectedCount, UUID actor) {
        if (expectedCount < 0 || actor == null) throw new IllegalArgumentException("Preview count and administrator are required");
        return transaction.execute(status -> {
            // Exclusive only during manual cleanup; normal push writers take the matching shared lock.
            jdbc.queryForList("select pg_advisory_xact_lock(474947, 1)");
            long count = preview(range).count();
            if (count != expectedCount) throw new Changed();
            UUID operation = UUID.randomUUID();
            jdbc.update("insert into gyg_audit_cleanup_operations(id,environment,from_date,till_date,actor_id,deleted_count) values (?,?,?,?,?,?)",
                    operation, range.environment().name(), range.from(), range.till(), actor, count);
            var args = range.args();
            jdbc.update("""
                    with removed as (delete from gyg_request_audit where %s returning id)
                    insert into gyg_audit_deleted_events(event_id,operation_id) select id,? from removed
                    """.formatted(WHERE), args[0], args[1], args[2], operation);
            return new Deleted(operation, range, count);
        });
    }
}
