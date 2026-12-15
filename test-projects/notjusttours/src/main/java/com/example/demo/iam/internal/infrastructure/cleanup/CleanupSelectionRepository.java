package com.example.demo.iam.internal.infrastructure.cleanup;

import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.shared.Page;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class CleanupSelectionRepository {

    private final JdbcTemplate jdbc;

    public CleanupSelectionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void create(UUID selectionId, UUID actorId, CleanupWindow window,
                       Instant preparedAt, List<UUID> accountIds) {
        requireBatch(accountIds);
        jdbc.update("""
                insert into customer_cleanup_selections
                    (id, actor_id, search_as_of, created_within_hours, minimum_age_hours,
                     prepared_at, expires_at, status, selected_count)
                values (?, ?, ?, ?, ?, ?, ?, 'PREPARED', ?)
                """, selectionId, actorId, utc(window.asOf()), window.createdWithinHours(),
                window.minimumAgeHours(), utc(preparedAt),
                utc(preparedAt.plus(24, ChronoUnit.HOURS)), accountIds.size());
        insertItems(selectionId, accountIds);
    }

    public void append(UUID selectionId, UUID actorId, List<UUID> accountIds) {
        requireBatch(accountIds);
        int updated = jdbc.update("""
                update customer_cleanup_selections
                set selected_count = selected_count + ?
                where id = ? and actor_id = ? and status = 'PREPARED'
                """, accountIds.size(), selectionId, actorId);
        if (updated != 1) {
            throw new IllegalStateException("Cleanup selection is unavailable for preparation.");
        }
        insertItems(selectionId, accountIds);
    }

    public Optional<Selection> find(UUID selectionId, UUID actorId, boolean lock) {
        String sql = """
                select * from customer_cleanup_selections
                where id = ? and actor_id = ?
                """ + (lock ? " for update" : "");
        return jdbc.query(sql, (rs, index) -> new Selection(
                rs.getObject("id", UUID.class),
                new CleanupWindow(instant(rs, "search_as_of"),
                        rs.getInt("created_within_hours"),
                        rs.getInt("minimum_age_hours")),
                instant(rs, "prepared_at"), instant(rs, "expires_at"),
                instant(rs, "confirmed_at"), rs.getString("status"),
                rs.getLong("selected_count")), selectionId, actorId)
                .stream().findFirst();
    }

    public void markConfirmed(UUID selectionId, UUID actorId, Instant confirmedAt) {
        int updated = jdbc.update("""
                update customer_cleanup_selections
                set status = 'RUNNING', confirmed_at = ?
                where id = ? and actor_id = ? and status = 'PREPARED'
                  and expires_at > ?
                """, utc(confirmedAt), selectionId, actorId, utc(confirmedAt));
        if (updated != 1) {
            throw new IllegalStateException("Cleanup selection could not be confirmed.");
        }
    }

    public Progress progress(UUID selectionId) {
        return jdbc.queryForObject("""
                select count(*) filter (where status = 'PENDING') as pending,
                       count(*) filter (where status = 'DELETED') as deleted,
                       count(*) filter (where status = 'SKIPPED') as skipped,
                       count(*) filter (where status = 'FAILED') as failed
                from customer_cleanup_items where selection_id = ?
                """, (rs, index) -> new Progress(
                rs.getLong("pending"), rs.getLong("deleted"),
                rs.getLong("skipped"), rs.getLong("failed")), selectionId);
    }

    public List<UUID> pendingIds(UUID selectionId, int limit) {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("Process between 1 and 100 accounts per request.");
        }
        return jdbc.queryForList("""
                select account_id from customer_cleanup_items
                where selection_id = ? and status = 'PENDING'
                order by account_id limit ?
                """, UUID.class, selectionId, limit);
    }

    /** A concurrent successful request may already have saved the outcome; never overwrite it. */
    public void markFailedIfPending(UUID selectionId, UUID accountId, Instant now) {
        jdbc.update("""
                update customer_cleanup_items
                set status = 'FAILED', reason_code = 'DELETE_FAILED', processed_at = ?
                where selection_id = ? and account_id = ? and status = 'PENDING'
                """, utc(now), selectionId, accountId);
    }

    public void completeIfFinished(UUID selectionId, Instant now) {
        jdbc.update("""
                update customer_cleanup_selections s set status = 'COMPLETED', completed_at = ?
                where s.id = ? and s.status = 'RUNNING'
                  and not exists (select 1 from customer_cleanup_items i
                      where i.selection_id = s.id and i.status = 'PENDING')
                """, utc(now), selectionId);
    }

    public Page<Item> items(Selection selection, int page, int size) {
        List<Item> items = jdbc.query("""
                select i.account_id, i.status, i.reason_code, i.processed_at,
                       u.email, u.state as account_state,
                       trim(concat_ws(' ', u.first_name, u.last_name)) as display_name,
                       p.created_at
                from customer_cleanup_items i
                left join users u on u.id = i.account_id
                left join customer_profiles p on p.user_id = i.account_id
                where i.selection_id = ?
                order by i.account_id
                limit ? offset ?
                """, (rs, index) -> new Item(
                rs.getObject("account_id", UUID.class),
                rs.getString("email"), rs.getString("display_name"),
                instant(rs, "created_at"), rs.getString("account_state"),
                rs.getString("status"), rs.getString("reason_code"),
                instant(rs, "processed_at")),
                selection.id(), size, (long) page * size);
        return new Page<>(items, page, size, selection.selectedCount());
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    public record Selection(
            UUID id,
            CleanupWindow window,
            Instant preparedAt,
            Instant expiresAt,
            Instant confirmedAt,
            String status,
            long selectedCount) {}

    public record Progress(long pending, long deleted, long skipped, long failed) {}

    public record Item(
            UUID accountId,
            String email,
            String displayName,
            Instant createdAt,
            String accountState,
            String status,
            String reasonCode,
            Instant processedAt) {}

    private void insertItems(UUID selectionId, List<UUID> accountIds) {
        jdbc.batchUpdate("""
                insert into customer_cleanup_items (selection_id, account_id)
                values (?, ?)
                """, accountIds, 1000, (statement, accountId) -> {
                    statement.setObject(1, selectionId);
                    statement.setObject(2, accountId);
                });
    }

    private static void requireBatch(List<UUID> accountIds) {
        if (accountIds.isEmpty() || accountIds.size() > 1000) {
            throw new IllegalArgumentException("Store between 1 and 1000 accounts per batch.");
        }
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
