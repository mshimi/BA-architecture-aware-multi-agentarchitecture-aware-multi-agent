package com.example.demo.admin.internal.application;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminException;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.iam.ChangeUserRoleUseCase;
import com.example.demo.iam.IamException;
import com.example.demo.iam.Role;
import com.example.demo.iam.SessionRevocation;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Take an administrator's access away: {@code iam} demotes the account back to a customer (it keeps working —
 * bookings, sign-in — just no longer as staff), this module marks the record revoked, and every live session
 * still carrying {@code ROLE_ADMIN} is ended. One transaction: a demotion that could not be recorded here is rolled
 * back.
 *
 * <p>Two rules stand in the way: nobody revokes themselves (someone else has to), and the last active holder of
 * {@link AdminPermission#MANAGE_ADMINS} cannot go, or nobody could manage administrators again.
 */
@UseCase
public class RevokeAdminUseCase {

    private final AdminRepository admins;
    private final ChangeUserRoleUseCase roles;
    private final SessionRevocation sessions;
    private final Clock clock;

    RevokeAdminUseCase(AdminRepository admins, ChangeUserRoleUseCase roles, SessionRevocation sessions, Clock clock) {
        this.admins = admins;
        this.roles = roles;
        this.sessions = sessions;
        this.clock = clock;
    }

    /**
     * @throws AdminException.CannotRevokeSelf    the actor named themselves
     * @throws AdminException.AdminNotFound       no such administrator
     * @throws AdminException.AdminRevoked        already revoked
     * @throws AdminException.LastManagingAdmin   the last MANAGE_ADMINS holder
     */
    @Transactional
    public void execute(UUID actorId, UUID adminId) {
        if (actorId != null && actorId.equals(adminId)) {
            throw new AdminException.CannotRevokeSelf();
        }
        Admin admin = admins.findById(adminId).orElseThrow(() -> new AdminException.AdminNotFound(adminId));
        if (!admin.isActive()) {
            throw new AdminException.AdminRevoked(adminId);
        }
        if (admin.has(AdminPermission.MANAGE_ADMINS) && admins.countActiveWith(AdminPermission.MANAGE_ADMINS) <= 1) {
            throw new AdminException.LastManagingAdmin(adminId);
        }

        Result<Void, IamException> demoted = roles.execute(new ChangeUserRoleUseCase.DemoteToCustomer(adminId));
        if (demoted instanceof Result.Failure<Void, IamException> failure && !selfHealing(failure.error())) {
            throw (RuntimeException) failure.error();
        }

        admin.revoke(actorId, clock.instant());
        admins.save(admin);
        sessions.endAllSessions(adminId);
    }

    /**
     * An account that is already not an admin (demoted or deleted by another path) is exactly the state a revoke
     * wants — the record is simply brought in line with it.
     */
    private static boolean selfHealing(IamException error) {
        return error instanceof IamException.UserNotFound
                || (error instanceof IamException.RoleChangeNotAllowed notAllowed
                        && notAllowed.currentRole() != Role.ADMIN);
    }
}
