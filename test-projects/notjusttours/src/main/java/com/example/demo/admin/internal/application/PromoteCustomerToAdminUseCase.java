package com.example.demo.admin.internal.application;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminException;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.iam.ChangeUserRoleUseCase;
import com.example.demo.iam.IamException;
import com.example.demo.iam.Role;
import com.example.demo.iam.SessionRevocation;
import com.example.demo.iam.UserDirectory;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Make an existing customer an administrator: {@code iam} changes the account's role, this module records the
 * administrator with the chosen permissions, and the customer's live sessions are ended — their next sign-in
 * mints an ADMIN token carrying the grants. A previously revoked admin is re-instated on the same record.
 *
 * <p>The record is written synchronously, before {@code UserRoleChanged} reaches this module's listener — which
 * therefore finds it and does not provision an empty one over it.
 */
@UseCase
public class PromoteCustomerToAdminUseCase {

    private final ChangeUserRoleUseCase roles;
    private final UserDirectory users;
    private final SessionRevocation sessions;
    private final AdminRepository admins;
    private final Clock clock;

    PromoteCustomerToAdminUseCase(ChangeUserRoleUseCase roles, UserDirectory users, SessionRevocation sessions,
            AdminRepository admins, Clock clock) {
        this.roles = roles;
        this.users = users;
        this.sessions = sessions;
        this.admins = admins;
        this.clock = clock;
    }

    /**
     * @param actorId the admin doing the promoting (recorded as the creator)
     * @return the administrator's id (= the user's id)
     * @throws AdminException.AlreadyAdmin  when the account already is one
     * @throws AdminException.NotACustomer  when the account holds another role (a supplier)
     * @throws AdminException.UserNotFound  when there is no such account
     */
    @Transactional
    public UUID execute(UUID actorId, UUID customerId, Set<AdminPermission> permissions) {
        Optional<Admin> existing = admins.findById(customerId);
        if (existing.isPresent() && existing.get().isActive()) {
            throw new AdminException.AlreadyAdmin(customerId);
        }

        Result<Void, IamException> changed = roles.execute(new ChangeUserRoleUseCase.MakeUserAdmin(customerId));
        if (changed instanceof Result.Failure<Void, IamException> failure) {
            throw translate(failure.error(), customerId);
        }

        UserDirectory.UserContact contact = users.findContact(customerId).orElse(null);
        String email = contact == null ? null : contact.email();
        String displayName = contact == null ? null : contact.displayName();
        Instant now = clock.instant();

        Admin admin;
        if (existing.isPresent()) {
            admin = existing.get();
            admin.recordAccountDetails(email, displayName);
            admin.reactivate(permissions, actorId, now);
        } else {
            admin = Admin.provision(customerId, email, displayName, permissions, actorId, now);
        }
        admins.save(admin);

        // A customer token is still valid until it expires; the new role and grants only exist on a fresh one.
        sessions.endAllSessions(customerId);
        return customerId;
    }

    private static RuntimeException translate(IamException error, UUID customerId) {
        return switch (error) {
            case IamException.UserNotFound ignored -> new AdminException.UserNotFound(customerId);
            case IamException.RoleChangeNotAllowed notAllowed -> notAllowed.currentRole() == Role.ADMIN
                    ? new AdminException.AlreadyAdmin(customerId)
                    : new AdminException.NotACustomer(customerId, notAllowed.currentRole());
            default -> (RuntimeException) error;
        };
    }
}
