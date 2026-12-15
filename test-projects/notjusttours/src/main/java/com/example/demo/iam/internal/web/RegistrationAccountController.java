package com.example.demo.iam.internal.web;

import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.user.UserState;
import java.util.List;
import java.util.UUID;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collections;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** Current IAM state, separate from customer marketing consent and signup-time evidence. */
@RestController
@RequestMapping("/api/admin/registration-security/accounts")
class RegistrationAccountController {

    private final JdbcTemplate jdbc;

    RegistrationAccountController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true, timeout = 3)
    public ResponseEntity<AccountStatus> get(@PathVariable UUID id) {
        List<AccountStatus> rows = jdbc.query("""
                select g.account_id, u.id as live_id, u.state, u.signup_source
                from iam_account_lifecycle g
                left join users u on u.id = g.account_id
                where g.account_id = ? and (u.id is not null or g.removed_at is not null)
                """, (rs, index) -> new AccountStatus(
                        rs.getObject("account_id", UUID.class),
                        rs.getObject("live_id") == null ? "REMOVED"
                                : rs.getString("state") == null ? "UNKNOWN" : UserState.valueOf(rs.getString("state")).name(),
                        rs.getString("signup_source") == null ? null
                                : SignupSource.valueOf(rs.getString("signup_source"))), id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found.");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(rows.getFirst());
    }

    // REMOVED is a read-model status, not a new state for a persisted User aggregate.
    // The retained marker proves permanent removal even after cleanup selections expire.
    public record AccountStatus(UUID id, String state, SignupSource signupSource) {}

    /** A bounded page lookup avoids one request/query per customer in the directory. */
    @GetMapping
    @Transactional(readOnly = true, timeout = 3)
    public ResponseEntity<List<AccountStatus>> statuses(@RequestParam List<UUID> ids) {
        if (ids.isEmpty() || ids.size() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supply 1–100 account IDs.");
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        var rows = jdbc.query("""
                select g.account_id, u.id as live_id, u.state, u.signup_source
                from iam_account_lifecycle g left join users u on u.id = g.account_id
                where (u.id is not null or g.removed_at is not null) and g.account_id in (
                """ + placeholders + ")", (rs, index) -> new AccountStatus(
                rs.getObject("account_id", UUID.class),
                rs.getObject("live_id") == null ? "REMOVED" : rs.getString("state") == null ? "UNKNOWN" : rs.getString("state"),
                rs.getString("signup_source") == null ? null : SignupSource.valueOf(rs.getString("signup_source"))),
                ids.toArray());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(rows);
    }

    /** Explicit allowlist: never serialize credential entities or password/token material. */
    @GetMapping("/{id}/details")
    @Transactional(readOnly = true, timeout = 3, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public ResponseEntity<AccountDetails> details(@PathVariable UUID id) {
        var rows = jdbc.query("""
                select g.account_id, g.removed_at, u.id as live_id, u.email, u.first_name, u.last_name, u.role,
                       u.state, u.signup_source, u.signup_initiator, u.supplier_id, u.pending_email,
                       u.failed_logins, u.locked_until, u.sessions_not_before
                from iam_account_lifecycle g left join users u on u.id = g.account_id
                where g.account_id = ? and (u.id is not null or g.removed_at is not null)
                """, (rs, index) -> new AccountDetails(
                rs.getObject("account_id", UUID.class), rs.getObject("live_id") == null ? "REMOVED"
                        : rs.getString("state") == null ? "UNKNOWN" : rs.getString("state"),
                rs.getString("signup_source"), rs.getString("email"), rs.getString("first_name"),
                rs.getString("last_name"), rs.getString("role"), rs.getString("signup_initiator"),
                rs.getObject("supplier_id", UUID.class), rs.getString("pending_email"),
                rs.getObject("failed_logins", Integer.class), instant(rs.getObject("locked_until", OffsetDateTime.class)),
                instant(rs.getObject("sessions_not_before", OffsetDateTime.class)),
                instant(rs.getObject("removed_at", OffsetDateTime.class)), List.of()), id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found.");
        var account = rows.getFirst();
        var credentials = jdbc.query("""
                select signup_source, provider_user_id, provider_email, provider_name, linked_at,
                       (password_hash is not null and password_hash <> '') as password_configured
                from user_credentials where user_id = ? order by signup_source
                """, (rs, index) -> new CredentialDetails(rs.getString("signup_source"),
                rs.getString("provider_user_id"), rs.getString("provider_email"), rs.getString("provider_name"),
                instant(rs.getObject("linked_at", OffsetDateTime.class)), rs.getBoolean("password_configured")), id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new AccountDetails(
                account.id(), account.state(), account.signupSource(), account.email(), account.firstName(),
                account.lastName(), account.role(), account.signupInitiator(), account.supplierId(), account.pendingEmail(),
                account.failedLogins(), account.lockedUntil(), account.sessionsNotBefore(), account.removedAt(), credentials));
    }

    private static Instant instant(OffsetDateTime value) { return value == null ? null : value.toInstant(); }

    public record CredentialDetails(String source, String providerUserId, String providerEmail,
            String providerName, Instant linkedAt, boolean passwordConfigured) {}

    public record AccountDetails(UUID id, String state, String signupSource, String email,
            String firstName, String lastName, String role, String signupInitiator, UUID supplierId,
            String pendingEmail, Integer failedLogins, Instant lockedUntil, Instant sessionsNotBefore,
            Instant removedAt, List<CredentialDetails> credentials) {}
}
