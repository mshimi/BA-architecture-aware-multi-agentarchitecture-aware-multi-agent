package com.example.demo.admin.internal.domain.admin;

import com.example.demo.admin.AdminEvent;
import com.example.demo.admin.AdminPermission;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * An administrator — the {@code admin} module's record of one member of staff: what they may do (their
 * {@link AdminPermission}s), whether their access stands, and who gave it and took it away.
 *
 * <p>The mirror image of the {@code customer} module's profile: <strong>1:1 with an {@code iam} account and keyed
 * by its id</strong>. {@code iam} stays the source of truth for identity, role and sign-in — the email and display
 * name here are copies for the module's own list, not a second authority. The account's role is what opens
 * {@code /api/admin/**}; this record is what says which permission-gated slices of it open too.
 *
 * <p>Permissions are a JSON document (a set of enum names) rather than a child table: one row per admin, replaced
 * atomically, read without a second fetch — the same shape as an excursion's guide languages. The two invariants
 * that need more than one row — nobody revokes themselves, and the last {@code MANAGE_ADMINS} holder cannot lose
 * it — are the use cases' to enforce, with the repository's count; the aggregate guards only its own state.
 */
@Entity
@Table(name = "admins")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Admin extends AbstractAggregateRoot<Admin> {

    /** The {@code iam} {@code User} id — an admin record is 1:1 with an account. */
    @Id
    @Column(name = "user_id")
    private UUID userId;

    /**
     * Optimistic lock: two admins editing the same colleague's permissions from two screens must not silently
     * last-write-win over each other. Primitive with a NOT NULL DEFAULT 0 column, for the same Hibernate reason as
     * everywhere else in this codebase (a null stored version NPEs on increment).
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Copy of the account's email, for the list — {@code iam} owns the real one. */
    @Column(name = "email")
    private String email;

    /** Copy of the account's display name, for the list — {@code iam} owns the real one. */
    @Column(name = "display_name")
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AdminStatus status;

    /** What this admin may do. Kept on revocation, so the record still says what they could do while they could. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "permissions")
    private Set<AdminPermission> permissions = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Which admin created this one — {@code null} when the platform did (seeded, backfilled, event-provisioned). */
    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_by")
    private UUID revokedBy;

    // ── Construction ────────────────────────────────────────────────────────────────────────────────

    /**
     * Bring an administrator into being with these permissions. {@code byAdminId} is the admin doing it, or
     * {@code null} for the platform (a seed, a backfill, a listener reacting to an iam event).
     */
    public static Admin provision(UUID userId, String email, String displayName, Set<AdminPermission> permissions,
            UUID byAdminId, Instant now) {
        Admin admin = new Admin();
        admin.userId = Objects.requireNonNull(userId, "userId");
        admin.email = email;
        admin.displayName = displayName;
        admin.status = AdminStatus.ACTIVE;
        admin.permissions = copyOf(permissions);
        admin.createdAt = Objects.requireNonNull(now, "now");
        admin.createdBy = byAdminId;
        admin.updatedAt = now;
        admin.updatedBy = byAdminId;
        admin.registerEvent(new AdminEvent.AdminProvisioned(userId, byAdminId, now));
        return admin;
    }

    // ── Mutation ────────────────────────────────────────────────────────────────────────────────────

    /** Refresh the copies of the account's contact details — no event, nothing about the admin changed. */
    public void recordAccountDetails(String email, String displayName) {
        this.email = email;
        this.displayName = displayName;
    }

    /**
     * Replace the whole permission set. Nothing happens — no version bump, no event — when the set is already
     * exactly this, so an idempotent PUT does not end the admin's sessions for no reason.
     *
     * @return whether anything changed
     * @throws IllegalStateException on a revoked admin — re-instate first
     */
    public boolean replacePermissions(Set<AdminPermission> newPermissions, UUID byAdminId, Instant now) {
        requireActive();
        Set<AdminPermission> replacement = copyOf(newPermissions);
        if (replacement.equals(this.permissions)) {
            return false;
        }
        this.permissions = replacement;
        touch(byAdminId, now);
        registerEvent(new AdminEvent.AdminPermissionsChanged(userId, byAdminId, now));
        return true;
    }

    /** Add one permission (a no-op if held). */
    public boolean grant(AdminPermission permission, UUID byAdminId, Instant now) {
        Set<AdminPermission> next = new LinkedHashSet<>(permissions);
        next.add(Objects.requireNonNull(permission, "permission"));
        return replacePermissions(next, byAdminId, now);
    }

    /** Take one permission away (a no-op if not held). */
    public boolean revokePermission(AdminPermission permission, UUID byAdminId, Instant now) {
        Set<AdminPermission> next = new LinkedHashSet<>(permissions);
        next.remove(Objects.requireNonNull(permission, "permission"));
        return replacePermissions(next, byAdminId, now);
    }

    /**
     * Take the access away. The row stays, permissions and all, as the record of what this admin could do and until
     * when. {@code byAdminId} is who did it — {@code null} when the platform reacted to the account losing its role.
     *
     * @throws IllegalStateException if already revoked
     */
    public void revoke(UUID byAdminId, Instant now) {
        requireActive();
        this.status = AdminStatus.REVOKED;
        this.revokedAt = Objects.requireNonNull(now, "now");
        this.revokedBy = byAdminId;
        touch(byAdminId, now);
        registerEvent(new AdminEvent.AdminRevoked(userId, byAdminId, now));
    }

    /**
     * Give a revoked admin their access back with these permissions — a second promotion reuses the row rather
     * than minting a new one, so the history stays in one place.
     *
     * @throws IllegalStateException if not revoked
     */
    public void reactivate(Set<AdminPermission> newPermissions, UUID byAdminId, Instant now) {
        if (status != AdminStatus.REVOKED) {
            throw new IllegalStateException("admin " + userId + " is not revoked");
        }
        this.status = AdminStatus.ACTIVE;
        this.permissions = copyOf(newPermissions);
        this.revokedAt = null;
        this.revokedBy = null;
        touch(byAdminId, now);
        registerEvent(new AdminEvent.AdminProvisioned(userId, byAdminId, now));
    }

    /**
     * The account was deleted: forget the copies of its personal data and end the access, if it still stood.
     * Idempotent — a redelivered {@code UserDeleted} finds nothing more to do.
     */
    public void erase(Instant now) {
        this.email = null;
        this.displayName = null;
        if (status == AdminStatus.ACTIVE) {
            revoke(null, now);
        }
    }

    // ── Reads ───────────────────────────────────────────────────────────────────────────────────────

    public boolean isActive() {
        return status == AdminStatus.ACTIVE;
    }

    public boolean has(AdminPermission permission) {
        return permissions.contains(permission);
    }

    /** The current permission set — a read-only view. */
    public Set<AdminPermission> permissions() {
        return Collections.unmodifiableSet(permissions);
    }

    public UUID userId() {
        return userId;
    }

    public String email() {
        return email;
    }

    public String displayName() {
        return displayName;
    }

    public AdminStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public UUID createdBy() {
        return createdBy;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public UUID updatedBy() {
        return updatedBy;
    }

    public Instant revokedAt() {
        return revokedAt;
    }

    public UUID revokedBy() {
        return revokedBy;
    }

    // ── Internals ───────────────────────────────────────────────────────────────────────────────────

    private void requireActive() {
        if (status != AdminStatus.ACTIVE) {
            throw new IllegalStateException("admin " + userId + " is revoked");
        }
    }

    private void touch(UUID byAdminId, Instant now) {
        this.updatedAt = Objects.requireNonNull(now, "now");
        this.updatedBy = byAdminId;
    }

    private static Set<AdminPermission> copyOf(Set<AdminPermission> permissions) {
        Set<AdminPermission> copy = new LinkedHashSet<>();
        if (permissions != null) {
            permissions.forEach(p -> copy.add(Objects.requireNonNull(p, "permission")));
        }
        return copy;
    }
}
