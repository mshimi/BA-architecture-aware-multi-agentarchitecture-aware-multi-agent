package com.example.demo.iam;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import java.util.Objects;
import java.util.UUID;

/**
 * Use case: bring a new administrator's <em>account</em> into being — an administrative action, called by the
 * {@code admin} module when an admin invites a colleague. Creates an {@link Role#ADMIN} account with no usable
 * password and immediately requests a password reset for it, so the invitee receives the "set your password"
 * link by mail (the existing reset flow; no new template) and nobody ever knows or transmits a password.
 *
 * <p>Only the account is iam's business. Which permissions the new admin holds, and the record of who invited
 * whom, belong to the {@code admin} module — which is why this returns just the new user's id.
 */
public interface AdminAccountUseCase {

    Result<UUID, IamException> execute(Command command);

    /** An admin-account request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {
    }

    /**
     * Invite a new administrator by email. Fails as {@link IamException.EmailAlreadyRegistered} when the address
     * already has an account of any role — an existing customer is promoted, not re-invited.
     */
    record Invite(Email email, UserName name) implements Command {
        public Invite {
            Objects.requireNonNull(email, "email");
            Objects.requireNonNull(name, "name");
        }
    }
}
