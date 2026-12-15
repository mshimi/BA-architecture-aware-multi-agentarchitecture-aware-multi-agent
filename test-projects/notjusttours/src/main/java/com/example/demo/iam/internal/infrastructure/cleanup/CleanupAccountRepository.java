package com.example.demo.iam.internal.infrastructure.cleanup;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class CleanupAccountRepository {

    private final JdbcTemplate jdbc;

    public CleanupAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Outcome> lockItem(UUID selectionId, UUID accountId) {
        return jdbc.query("""
                select status, reason_code, processed_at from customer_cleanup_items
                where selection_id = ? and account_id = ? for update
                """, (rs, index) -> new Outcome(accountId, rs.getString("status"),
                rs.getString("reason_code"), rs.getTimestamp("processed_at") == null
                        ? null : rs.getTimestamp("processed_at").toInstant()),
                selectionId, accountId).stream().findFirst();
    }

    /** Users first, then lifecycle: waits for earlier reference writers before fresh final checks. */
    public boolean lockAccount(UUID accountId) {
        if (jdbc.queryForList("select id from users where id = ? for update",
                UUID.class, accountId).isEmpty()) {
            return false;
        }
        var live = jdbc.queryForList("""
                select removed_at is null from iam_account_lifecycle
                where account_id = ? for update
                """, Boolean.class, accountId);
        if (live.size() != 1 || !live.getFirst()) {
            throw new IllegalStateException("Account lifecycle is inconsistent.");
        }
        // Existing rows can change their eligibility fields without changing their account reference.
        // New rows/reassignments are already blocked by the lifecycle lock and reference triggers.
        jdbc.queryForList("select user_id from customer_profiles where user_id = ? for update",
                UUID.class, accountId);
        jdbc.queryForList("select id from user_credentials where user_id = ? order by id for update",
                UUID.class, accountId);
        return true;
    }

    /** IAM-owned signup data only; module participants remove their own disposable data. */
    public void deleteAccount(UUID accountId) {
        jdbc.update("delete from tokens where user_id = ?", accountId);
        jdbc.update("delete from user_credentials where user_id = ?", accountId);
        if (jdbc.update("delete from users where id = ?", accountId) != 1) {
            throw new IllegalStateException("Account changed during cleanup.");
        }
        // The users deletion trigger retains iam_account_lifecycle.removed_at atomically.
    }

    public Outcome finish(UUID selectionId, UUID accountId, String status, String reason, Instant now) {
        if (!("DELETED".equals(status) && reason == null)
                && !("SKIPPED".equals(status) && reason != null)) {
            throw new IllegalArgumentException("Expected a deleted or skipped cleanup outcome.");
        }
        int updated = jdbc.update("""
                update customer_cleanup_items set status = ?, reason_code = ?, processed_at = ?
                where selection_id = ? and account_id = ? and status = 'PENDING'
                """, status, reason, OffsetDateTime.ofInstant(now, ZoneOffset.UTC), selectionId, accountId);
        if (updated != 1) {
            throw new IllegalStateException("Cleanup item changed during processing.");
        }
        return new Outcome(accountId, status, reason, now);
    }

    public record Outcome(UUID accountId, String status, String reasonCode, Instant processedAt) {}
}
