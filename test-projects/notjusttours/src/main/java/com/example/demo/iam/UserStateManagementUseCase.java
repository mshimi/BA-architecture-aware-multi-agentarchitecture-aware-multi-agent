package com.example.demo.iam;

import com.example.demo.shared.domain.Result;
import java.util.Objects;
import java.util.UUID;

/**
 * Use case: manage a user account's lifecycle state — deactivate, reactivate, suspend (admin removal),
 * reinstate, and delete (self soft-delete). The command variants mirror the
 * {@link com.example.demo.iam.internal.domain.user.UserState} transitions; some are administrative
 * (suspend / reinstate), others self-service (delete).
 *
 * <p>Every command targets a {@link Command#userId() user}; the disabling actions ({@link Suspend},
 * {@link Deactivate}) also carry a {@code reason} for the audit trail.
 */
public interface UserStateManagementUseCase {

    Result<Void, IamException> execute(Command command);

    /** A state-change request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {

        /** The account the state change targets. */
        UUID userId();
    }

    /** Temporarily disable an account (ACTIVE → DEACTIVATED), recording why. */
    record Deactivate(UUID userId, String reason) implements Command {
        public Deactivate {
            Objects.requireNonNull(userId, "userId");
            reason = requireReason(reason);
        }
    }

    /** Re-enable a disabled account (DEACTIVATED → ACTIVE). */
    record Reactivate(UUID userId) implements Command {
        public Reactivate {
            Objects.requireNonNull(userId, "userId");
        }
    }

    /** Admin removal of an account (→ SUSPENDED), recording why. */
    record Suspend(UUID userId, String reason) implements Command {
        public Suspend {
            Objects.requireNonNull(userId, "userId");
            reason = requireReason(reason);
        }
    }

    /** Admin reinstatement of a suspended account (SUSPENDED → ACTIVE). */
    record Reinstate(UUID userId) implements Command {
        public Reinstate {
            Objects.requireNonNull(userId, "userId");
        }
    }

    /** The user erases their own account (→ DELETED, terminal). */
    record Delete(UUID userId) implements Command {
        public Delete {
            Objects.requireNonNull(userId, "userId");
        }
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
        return reason.trim();
    }
}