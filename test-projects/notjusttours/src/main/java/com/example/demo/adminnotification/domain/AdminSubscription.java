package com.example.demo.adminnotification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * An admin's follow preferences — which {@link AdminEventType}s they receive. Stored only once an admin
 * <strong>deviates</strong> from the default: an admin with no row follows {@link AdminEventType#DEFAULTS all types}.
 * {@link #following()} materializes the effective set (a persisted set, or the default when the row was just created
 * from the default). Follow / unfollow mutate the set; unfollowing from the default first materializes "all minus one".
 */
@Entity
@Table(name = "admin_subscriptions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminSubscription {

    @Id
    @Column(name = "admin_id")
    private UUID adminId;

    /** The followed event kinds, persisted as a JSON array of enum names. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "followed_types")
    private Set<AdminEventType> followed;

    private AdminSubscription(UUID adminId, Set<AdminEventType> followed) {
        this.adminId = adminId;
        this.followed = EnumSet.copyOf(followed.isEmpty() ? EnumSet.noneOf(AdminEventType.class) : followed);
    }

    /** A subscription seeded from the defaults (follow all) — the starting point when an admin first customizes. */
    public static AdminSubscription defaultFor(UUID adminId) {
        return new AdminSubscription(adminId, AdminEventType.DEFAULTS);
    }

    /** Follow an event kind (idempotent). */
    public void follow(AdminEventType type) {
        Set<AdminEventType> next = current();
        next.add(type);
        this.followed = next;
    }

    /** Unfollow an event kind (idempotent). */
    public void unfollow(AdminEventType type) {
        Set<AdminEventType> next = current();
        next.remove(type);
        this.followed = next;
    }

    public boolean follows(AdminEventType type) {
        return current().contains(type);
    }

    public UUID adminId() {
        return adminId;
    }

    /** The effective followed set (a defensive copy). */
    public Set<AdminEventType> following() {
        return current();
    }

    private EnumSet<AdminEventType> current() {
        return followed == null || followed.isEmpty()
                ? EnumSet.noneOf(AdminEventType.class)
                : EnumSet.copyOf(followed);
    }
}
