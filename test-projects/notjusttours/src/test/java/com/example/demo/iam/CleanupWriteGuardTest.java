package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Transactional
class CleanupWriteGuardTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void tracksExistingAndNewAccountsAndRetainsRemovalMarkers() {
        UUID id = seed();
        assertThat(jdbc.queryForObject("""
                select count(*) from users u
                left join iam_account_lifecycle g on g.account_id = u.id
                where g.account_id is null
                """, Long.class)).isZero();
        jdbc.update("delete from users where id = ?", id);
        assertThat(jdbc.queryForObject("""
                select removed_at is not null
                from iam_account_lifecycle where account_id = ?
                """, Boolean.class, id)).isTrue();
    }

    @Test
    void installsGuardsOnEveryRequiredReferenceTable() {
        assertThat(jdbc.queryForList("""
                select c.relname
                from pg_trigger t join pg_class c on c.oid = t.tgrelid
                join pg_namespace n on n.oid = c.relnamespace
                where t.tgname = 'iam_cleanup_guard'
                  and n.nspname = current_schema()
                  and not t.tgisinternal
                """, String.class)).containsExactlyInAnyOrder(
                "admins", "excursion_visits", "cart_items", "orders",
                "customer_credit_accounts", "credit_payout_requests",
                "fulfilment_bookings", "customer_favorites", "reviews",
                "media", "media_staging", "promo_codes", "promo_code_redemptions",
                "customer_notifications", "support_tickets", "support_ticket_messages",
                "customer_profiles", "tokens", "user_credentials");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "FAVORITE", "CREDIT", "MEDIA", "PROMO", "PROFILE", "TOKEN", "CREDENTIAL"
    })
    void rejectsLateWritesAfterPermanentRemoval(String kind) {
        UUID id = seed();
        jdbc.update("delete from users where id = ?", id);
        expectSqlState(() -> insertReference(kind, id), "23503");
    }

    @Test
    void rejectsMovingAnExistingReferenceToARemovedAccount() {
        UUID removed = seed();
        jdbc.update("delete from users where id = ?", removed);
        UUID guest = UUID.randomUUID();
        favorite(guest);
        expectSqlState(() -> jdbc.update("""
                update customer_favorites set user_id = ? where user_id = ?
                """, removed, guest), "23503");
    }

    @Test
    void allowsGuestReferencesWithoutCreatingLifecycleRows() {
        UUID guest = UUID.randomUUID();
        favorite(guest);
        assertThat(favoriteCount(guest)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select count(*) from iam_account_lifecycle where account_id = ?
                """, Long.class, guest)).isZero();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void anEarlierReferenceWriterBlocksTheCleanupLock() {
        UUID id = seed();
        var transaction = new TransactionTemplate(transactions);
        try (var executor = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(status -> {
                favorite(id);
                var cleanup = executor.submit(() ->
                        transaction.executeWithoutResult(ignored -> {
                            jdbc.execute("set local lock_timeout = '500ms'");
                            lockLifecycle(id);
                        }));
                expectSqlState(() -> cleanup.get(5, TimeUnit.SECONDS), "55P03");
            });
            assertThat(favoriteCount(id)).isEqualTo(1);
        } finally {
            removeFixture(id);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void cleanupBlocksLateWritesButDoesNotLockAnotherAccount() {
        UUID removed = seed();
        UUID other = seed();
        var transaction = new TransactionTemplate(transactions);
        try (var executor = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(status -> {
                lockLifecycle(removed);
                jdbc.update("delete from users where id = ?", removed);

                var unrelated = executor.submit(() ->
                        transaction.executeWithoutResult(ignored -> {
                            jdbc.execute("set local lock_timeout = '500ms'");
                            favorite(other);
                        }));
                try {
                    unrelated.get(5, TimeUnit.SECONDS);
                } catch (Exception failure) {
                    throw new AssertionError("Unrelated account was blocked", failure);
                }

                var lateWrite = executor.submit(() ->
                        transaction.executeWithoutResult(ignored -> {
                            jdbc.execute("set local lock_timeout = '500ms'");
                            favorite(removed);
                        }));
                expectSqlState(() -> lateWrite.get(5, TimeUnit.SECONDS), "55P03");
            });

            expectSqlState(() -> transaction.executeWithoutResult(
                    status -> favorite(removed)), "23503");
            assertThat(favoriteCount(removed)).isZero();
            assertThat(favoriteCount(other)).isEqualTo(1);
        } finally {
            removeFixture(removed);
            removeFixture(other);
        }
    }

    private void lockLifecycle(UUID id) {
        jdbc.queryForObject("""
                select account_id from iam_account_lifecycle
                where account_id = ? for update
                """, UUID.class, id);
    }

    private UUID seed() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Cleanup guard test', 0, 'CUSTOMER', 'EMAIL',
                        'PENDING_VERIFICATION', 0)
                """, id, id + "@example.invalid");
        return id;
    }

    private void favorite(UUID id) {
        insertReference("FAVORITE", id);
    }

    private int insertReference(String kind, UUID id) {
        return switch (kind) {
            case "FAVORITE" -> jdbc.update("""
                    insert into customer_favorites
                        (id, user_id, user_role, excursion_id, liked_at)
                    values (?, ?, 'CUSTOMER', 'cleanup-guard-test', current_timestamp)
                    """, UUID.randomUUID(), id);
            case "CREDIT" -> jdbc.update("""
                    insert into customer_credit_accounts (id, customer_id, status, version)
                    values (?, ?, 'USABLE', 0)
                    """, UUID.randomUUID(), id);
            case "MEDIA" -> jdbc.update("""
                    insert into media (id, privacy, owner_user_id, type)
                    values (?, 'PRIVATE', ?, 'FILE')
                    """, UUID.randomUUID(), id.toString());
            case "PROMO" -> jdbc.update("""
                    insert into promo_codes
                        (id, code, active, percentage, redeemed_count,
                         created_at, created_by_admin_id, customer_ids)
                    values (?, ?, true, 10, 0, current_timestamp, ?,
                            jsonb_build_array(cast(? as text)))
                    """, UUID.randomUUID(), UUID.randomUUID().toString().replace("-", ""),
                    UUID.randomUUID(), id.toString());
            case "PROFILE" -> jdbc.update("""
                    insert into customer_profiles (user_id, created_at, version)
                    values (?, current_timestamp, 0)
                    """, id);
            case "TOKEN" -> jdbc.update("""
                    insert into tokens (id, user_id, type, token_hash)
                    values (?, ?, 'EMAIL_VERIFICATION', ?)
                    """, UUID.randomUUID(), id, UUID.randomUUID().toString());
            case "CREDENTIAL" -> jdbc.update("""
                    insert into user_credentials (id, user_id, signup_source)
                    values (?, ?, 'EMAIL')
                    """, UUID.randomUUID(), id);
            default -> throw new IllegalArgumentException("Unknown reference kind");
        };
    }

    private long favoriteCount(UUID id) {
        return jdbc.queryForObject("""
                select count(*) from customer_favorites where user_id = ?
                """, Long.class, id);
    }

    private void removeFixture(UUID id) {
        jdbc.update("delete from customer_favorites where user_id = ?", id);
        jdbc.update("delete from users where id = ?", id);
        jdbc.update("delete from iam_account_lifecycle where account_id = ?", id);
    }

    private void expectSqlState(ThrowingCallable operation, String code) {
        assertThatThrownBy(operation).rootCause()
                .isInstanceOfSatisfying(SQLException.class,
                        cause -> assertThat(cause.getSQLState()).isEqualTo(code));
    }
}
