package com.example.demo.admin.internal.application;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminException;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.iam.AdminAccountUseCase;
import com.example.demo.iam.IamException;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Invite a colleague: {@code iam} creates the ADMIN account (with no password — the invitee sets one from the
 * mail the reset flow sends), and this module records the administrator with the permissions the inviter chose.
 * One transaction: an invitation that could not be recorded here does not leave a passwordless admin account
 * behind in iam.
 *
 * <p>The record is written synchronously, before the {@code UserRegistered} event reaches this module's own
 * listener — which therefore finds it and leaves the curated permission set alone.
 */
@UseCase
public class InviteAdminUseCase {

    private final AdminAccountUseCase accounts;
    private final AdminRepository admins;
    private final Clock clock;

    InviteAdminUseCase(AdminAccountUseCase accounts, AdminRepository admins, Clock clock) {
        this.accounts = accounts;
        this.admins = admins;
        this.clock = clock;
    }

    /**
     * @param actorId the admin doing the inviting (recorded as the creator)
     * @return the new administrator's id (= the new user's id)
     * @throws AdminException.EmailAlreadyRegistered when the address already has an account of any role
     */
    @Transactional
    public UUID execute(UUID actorId, Email email, UserName name, Set<AdminPermission> permissions) {
        Result<UUID, IamException> created = accounts.execute(new AdminAccountUseCase.Invite(email, name));
        UUID userId = switch (created) {
            case Result.Success<UUID, IamException> success -> success.value();
            case Result.Failure<UUID, IamException> failure -> throw translate(failure.error(), email);
        };
        admins.save(Admin.provision(userId, email.value(), name.displayName(), permissions, actorId,
                clock.instant()));
        return userId;
    }

    private static RuntimeException translate(IamException error, Email email) {
        if (error instanceof IamException.EmailAlreadyRegistered) {
            return new AdminException.EmailAlreadyRegistered(email.value());
        }
        // Anything else is not an expected outcome of an invitation — let it surface as what it is.
        return (RuntimeException) error;
    }
}
