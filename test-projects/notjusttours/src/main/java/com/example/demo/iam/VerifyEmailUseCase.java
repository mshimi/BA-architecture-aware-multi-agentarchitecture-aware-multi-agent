package com.example.demo.iam;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import java.util.Objects;
import java.util.UUID;

/**
 * Use case: confirm a user's email address. A newly registered email account starts
 * {@code PENDING_VERIFICATION} and cannot sign in until the address is confirmed — this use case
 * (re)sends the verification link and confirms it from the token.
 */
public interface VerifyEmailUseCase {

    Result<Void, IamException> execute(Command command);

    /** An email-verification request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {
    }

    /** (Re)send the verification link to the pending account with this email. */
    record Resend(Email email) implements Command {
        public Resend {
            Objects.requireNonNull(email, "email");
        }
    }

    /** Issue for the original registration only; never resolve a replacement account by email. */
    record IssueForRegistration(UUID userId, Email email) implements Command {
        public IssueForRegistration {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(email, "email");
        }
    }

    /** Confirm the address using the raw token from the verification link. */
    record Confirm(String rawToken) implements Command {
        public Confirm {
            if (rawToken == null || rawToken.isBlank()) {
                throw new IllegalArgumentException("rawToken must not be blank");
            }
        }
    }
}
