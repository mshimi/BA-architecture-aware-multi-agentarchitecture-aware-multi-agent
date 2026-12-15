package com.example.demo.iam;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserPassword;
import java.util.Objects;
import java.util.UUID;

/**
 * Move an email + password account's sign-in address — with the NEW mailbox proving itself first.
 * {@code Request} re-checks the caller's password (a live session is not proof enough to point the account
 * at another mailbox), stamps the pending address and mails the confirmation link to it; {@code Confirm}
 * consumes that link's token, lands the move and cuts every session — standing JWTs embed the old address.
 * Social accounts are refused here: their address is a contact detail the customer profile owns.
 * See {@code docs/features/email-change.md}.
 */
public interface ChangeEmailUseCase {

    Result<Void, IamException> execute(Command command);

    /** An email-change request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {
    }

    /** Ask to move the signed-in account to {@code newEmail}, proving the ask with the current password. */
    record Request(UUID userId, Email newEmail, UserPassword currentPassword) implements Command {
        public Request {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(newEmail, "newEmail");
            Objects.requireNonNull(currentPassword, "currentPassword");
        }
    }

    /** Land the move using the raw token from the confirmation link the new mailbox received. */
    record Confirm(String rawToken) implements Command {
        public Confirm {
            if (rawToken == null || rawToken.isBlank()) {
                throw new IllegalArgumentException("rawToken must not be blank");
            }
        }
    }
}
