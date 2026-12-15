package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.CleanupSelectionRetention;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CleanupSelectionRetentionHandler implements CleanupSelectionRetention {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public CleanupSelectionRetentionHandler(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 3)
    public int removeExpiredBatch() {
        var expired = jdbc.queryForList("""
                select id from customer_cleanup_selections
                where expires_at <= ?
                order by expires_at, id limit 1 for update skip locked
                """, UUID.class, OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        if (expired.isEmpty()) return 0;
        UUID selectionId = expired.getFirst();
        // Every deletion/progress writer locks the selection first. The lock protects this page too.
        // Drain items explicitly: cascading a very large selection in one transaction is unbounded.
        int items = jdbc.update("""
                delete from customer_cleanup_items
                where selection_id = ? and account_id in (
                    select account_id from customer_cleanup_items
                    where selection_id = ? order by account_id limit 1000
                )
                """, selectionId, selectionId);
        int selections = jdbc.update("""
                delete from customer_cleanup_selections s
                where s.id = ? and not exists (
                    select 1 from customer_cleanup_items i where i.selection_id = s.id
                )
                """, selectionId);
        return items + selections;
    }
}
