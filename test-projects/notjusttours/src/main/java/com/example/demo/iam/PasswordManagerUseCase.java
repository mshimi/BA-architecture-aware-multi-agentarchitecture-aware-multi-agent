package com.example.demo.iam;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserPassword;
import java.util.Objects;
import java.util.UUID;

/**
 * Use case: the forgotten-password flow — request a reset link, then set a new password from the token
 * in that link — plus changing the password of a signed-in account. Applies to email accounts only
 * (OAuth accounts have no password).
 */
public interface PasswordManagerUseCase {

    Result<Void, IamException> execute(Command command);

    /**
     * Whether a reset link is still usable — a read for the reset page, consuming nothing.
     *
     * <p>Exists so the page can say "this link was already used" the moment it opens, instead of
     * letting the user type a new password against a dead link and fail on submit. Not an oracle worth
     * guarding beyond the endpoint's ordinary rate limit: the token is unguessably random, and the
     * consuming endpoint would answer the same question anyway — destructively.
     */
    boolean resetTokenUsable(String rawToken);

    /** A password-management request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {
    }

    /**
     * Begin a reset: email a reset link to the account ("forgot password"). A silent no-op for an
     * unknown / non-email account, so it cannot be used to probe which addresses are registered.
     */
    record Request(Email email) implements Command {
        public Request {
            Objects.requireNonNull(email, "email");
        }
    }

    /** Complete a reset: set {@code newPassword} using the raw token from the reset link. */
    record Confirm(String rawToken, UserPassword newPassword) implements Command {
        public Confirm {
            if (rawToken == null || rawToken.isBlank()) {
                throw new IllegalArgumentException("rawToken must not be blank");
            }
            Objects.requireNonNull(newPassword, "newPassword");
        }
    }

    /**
     * Change the password of a signed-in account: verify {@code currentPassword}, then set
     * {@code newPassword}. The {@code userId} identifies the authenticated caller (e.g. from the JWT).
     */
    record Change(UUID userId, UserPassword currentPassword, UserPassword newPassword) implements Command {
        public Change {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(currentPassword, "currentPassword");
            Objects.requireNonNull(newPassword, "newPassword");
        }
    }
}