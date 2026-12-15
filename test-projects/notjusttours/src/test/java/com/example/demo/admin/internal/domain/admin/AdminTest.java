package com.example.demo.admin.internal.domain.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.admin.AdminEvent;
import com.example.demo.admin.AdminPermission;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AbstractAggregateRoot;

/** The {@link Admin} aggregate's own rules — no Spring, no DB. */
class AdminTest {

    private static final Instant T0 = Instant.parse("2026-08-17T10:00:00Z");
    private static final UUID ACTOR = UUID.randomUUID();

    private static Admin fresh(Set<AdminPermission> permissions) {
        return Admin.provision(UUID.randomUUID(), "grace@example.com", "Grace Hopper", permissions, ACTOR, T0);
    }

    @Test
    void provisionIsActiveWithExactlyTheGivenPermissionsAndSaysSo() {
        Admin admin = fresh(Set.of(AdminPermission.MANAGE_ADMINS, AdminPermission.MANAGE_CREDITS));

        assertThat(admin.isActive()).isTrue();
        assertThat(admin.status()).isEqualTo(AdminStatus.ACTIVE);
        assertThat(admin.permissions()).containsExactlyInAnyOrder(AdminPermission.MANAGE_ADMINS, AdminPermission.MANAGE_CREDITS);
        assertThat(admin.has(AdminPermission.MANAGE_ADMINS)).isTrue();
        assertThat(admin.has(AdminPermission.MANAGE_PAYOUTS)).isFalse();
        assertThat(admin.createdBy()).isEqualTo(ACTOR);
        assertThat(admin.createdAt()).isEqualTo(T0);
        assertThat(countOf(admin, AdminEvent.AdminProvisioned.class)).isEqualTo(1);
        // the read view is a copy — nobody edits the set from outside
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> admin.permissions().add(AdminPermission.MANAGE_PAYOUTS));
    }

    /** An idempotent PUT of the same set must not end anyone's sessions — so it reports "nothing changed". */
    @Test
    void replacingWithTheSameSetIsANoOp() {
        Admin admin = fresh(Set.of(AdminPermission.MANAGE_ADMINS));

        boolean changed = admin.replacePermissions(Set.of(AdminPermission.MANAGE_ADMINS), ACTOR, T0.plusSeconds(60));

        assertThat(changed).isFalse();
        assertThat(admin.updatedAt()).isEqualTo(T0);
        assertThat(countOf(admin, AdminEvent.AdminPermissionsChanged.class)).isZero();
    }

    @Test
    void replacingGrantingAndRevokingAPermissionTouchAndAnnounce() {
        Admin admin = fresh(Set.of(AdminPermission.MANAGE_ADMINS));
        UUID other = UUID.randomUUID();

        assertThat(admin.grant(AdminPermission.MANAGE_CREDITS, other, T0.plusSeconds(1))).isTrue();
        assertThat(admin.grant(AdminPermission.MANAGE_CREDITS, other, T0.plusSeconds(2))).isFalse(); // already held
        assertThat(admin.revokePermission(AdminPermission.MANAGE_ADMINS, other, T0.plusSeconds(3))).isTrue();

        assertThat(admin.permissions()).containsExactly(AdminPermission.MANAGE_CREDITS);
        assertThat(admin.updatedBy()).isEqualTo(other);
        assertThat(admin.updatedAt()).isEqualTo(T0.plusSeconds(3));
        assertThat(countOf(admin, AdminEvent.AdminPermissionsChanged.class)).isEqualTo(2);
    }

    @Test
    void revokeKeepsThePermissionsForTheRecordAndRefusesASecondTime() {
        Admin admin = fresh(Set.of(AdminPermission.MANAGE_ADMINS));
        UUID revoker = UUID.randomUUID();

        admin.revoke(revoker, T0.plusSeconds(10));

        assertThat(admin.isActive()).isFalse();
        assertThat(admin.status()).isEqualTo(AdminStatus.REVOKED);
        assertThat(admin.revokedBy()).isEqualTo(revoker);
        assertThat(admin.revokedAt()).isEqualTo(T0.plusSeconds(10));
        assertThat(admin.permissions()).containsExactly(AdminPermission.MANAGE_ADMINS); // what they COULD do, kept
        assertThat(countOf(admin, AdminEvent.AdminRevoked.class)).isEqualTo(1);
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> admin.revoke(revoker, T0));
        // and a revoked admin cannot be edited — re-instate first
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> admin.replacePermissions(Set.of(), revoker, T0));
    }

    @Test
    void reactivateReusesTheRowWithTheNewPermissions() {
        Admin admin = fresh(Set.of(AdminPermission.MANAGE_ADMINS));
        admin.revoke(ACTOR, T0.plusSeconds(10));

        admin.reactivate(Set.of(AdminPermission.MANAGE_CONTENT), ACTOR, T0.plusSeconds(20));

        assertThat(admin.isActive()).isTrue();
        assertThat(admin.permissions()).containsExactly(AdminPermission.MANAGE_CONTENT);
        assertThat(admin.revokedAt()).isNull();
        assertThat(admin.revokedBy()).isNull();
        assertThat(countOf(admin, AdminEvent.AdminProvisioned.class)).isEqualTo(2); // once minted, once re-instated
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> admin.reactivate(Set.of(), ACTOR, T0)); // not revoked
    }

    @Test
    void eraseForgetsThePersonalCopiesAndEndsTheAccessIdempotently() {
        Admin admin = fresh(Set.of(AdminPermission.MANAGE_ADMINS));

        admin.erase(T0.plusSeconds(5));
        admin.erase(T0.plusSeconds(6)); // a redelivered UserDeleted finds nothing more to do

        assertThat(admin.email()).isNull();
        assertThat(admin.displayName()).isNull();
        assertThat(admin.status()).isEqualTo(AdminStatus.REVOKED);
        assertThat(admin.revokedBy()).isNull(); // the platform did it, not an admin
        assertThat(countOf(admin, AdminEvent.AdminRevoked.class)).isEqualTo(1);
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> events(Admin admin) {
        try {
            Method m = AbstractAggregateRoot.class.getDeclaredMethod("domainEvents");
            m.setAccessible(true);
            return (Collection<Object>) m.invoke(admin);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long countOf(Admin admin, Class<?> type) {
        return events(admin).stream().filter(type::isInstance).count();
    }
}
