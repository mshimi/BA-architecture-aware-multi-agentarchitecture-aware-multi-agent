package com.example.demo.admin.internal.application;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminException;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.iam.SessionRevocation;
import com.example.demo.shared.annotations.UseCase;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Replace what an administrator may do. Their sessions are ended afterwards, because permissions live in the
 * token: the next sign-in mints the new set, and until then the old token — with the old grants — is dead. An
 * unchanged set is a no-op and ends nothing.
 *
 * <p>Guards the lockout: the last active holder of {@link AdminPermission#MANAGE_ADMINS} cannot have it taken away,
 * or nobody could ever manage administrators again. (Two operators stripping the last two holders at the very same
 * instant could still both pass the count — accepted for now; a transaction-scoped advisory lock is the one-line
 * hardening if it ever matters.)
 */
@UseCase
public class SetAdminPermissionsUseCase {

    private final AdminRepository admins;
    private final SessionRevocation sessions;
    private final Clock clock;

    SetAdminPermissionsUseCase(AdminRepository admins, SessionRevocation sessions, Clock clock) {
        this.admins = admins;
        this.sessions = sessions;
        this.clock = clock;
    }

    /**
     * @throws AdminException.AdminNotFound       no such administrator
     * @throws AdminException.AdminRevoked        the administrator's access is revoked
     * @throws AdminException.LastManagingAdmin   the change would leave nobody with MANAGE_ADMINS
     */
    @Transactional
    public void execute(UUID actorId, UUID adminId, Set<AdminPermission> permissions) {
        Admin admin = admins.findById(adminId).orElseThrow(() -> new AdminException.AdminNotFound(adminId));
        if (!admin.isActive()) {
            throw new AdminException.AdminRevoked(adminId);
        }
        boolean losesManageAdmins = admin.has(AdminPermission.MANAGE_ADMINS)
                && (permissions == null || !permissions.contains(AdminPermission.MANAGE_ADMINS));
        if (losesManageAdmins && admins.countActiveWith(AdminPermission.MANAGE_ADMINS) <= 1) {
            throw new AdminException.LastManagingAdmin(adminId);
        }
        if (!admin.replacePermissions(permissions, actorId, clock.instant())) {
            return;
        }
        admins.save(admin);
        sessions.endAllSessions(adminId);
    }
}
