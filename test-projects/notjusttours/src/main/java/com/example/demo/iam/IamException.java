package com.example.demo.iam;

import com.example.demo.shared.inputs.Email;
import java.util.UUID;

/**
 * Sealed hierarchy of iam domain-rule violations — the typed exceptions the iam use cases throw, so
 * callers (e.g. web advice) can exhaustively {@code switch} when mapping failures to responses.
 *
 * <p>An interface cannot extend {@link Throwable}, so each variant is a {@code final}
 * {@link RuntimeException} that <em>implements</em> this interface: throwable / catchable as a
 * {@code RuntimeException}, while the closed set enables exhaustive handling. Variants are nested
 * below, so the {@code permits} clause is inferred.
 */
public sealed interface IamException {

    /** Registration attempted with an email that already has an account. */
    final class EmailAlreadyRegistered extends RuntimeException implements IamException {
        public EmailAlreadyRegistered(Email email) {
            super("Email already registered: " + email.value());
        }
    }

    /** Authentication failed — unknown email or wrong password (kept generic so it cannot probe accounts). */
    final class InvalidCredentials extends RuntimeException implements IamException {
        public InvalidCredentials() {
            super("Invalid email or password");
        }
    }

    /** The account exists but is deactivated or soft-deleted. */
    final class AccountInactive extends RuntimeException implements IamException {
        public AccountInactive() {
            super("Account is inactive");
        }
    }

    /**
     * The password was RIGHT but the account's email is still unconfirmed ({@code PENDING_VERIFICATION}).
     * Distinct from {@link AccountInactive} so the client can offer "resend the verification mail" instead
     * of a dead-end "account inactive". Only ever raised after a successful password check — an unverified
     * account must not be probeable with wrong passwords.
     */
    final class EmailNotVerified extends RuntimeException implements IamException {
        public EmailNotVerified() {
            super("Please confirm your email address first — check your inbox for the verification link");
        }
    }

    /**
     * Too many consecutive failed sign-ins — password login is briefly refused, right password or wrong.
     * Says only that the account is locked, never whether the password would have been correct.
     */
    final class AccountLocked extends RuntimeException implements IamException {
        public AccountLocked() {
            super("Too many failed sign-in attempts — the account is locked for a few minutes. Try again later.");
        }
    }

    /** No account exists for the referenced id (e.g. a state-management command targeting an unknown user). */
    final class UserNotFound extends RuntimeException implements IamException {
        public UserNotFound(UUID userId) {
            super("User not found: " + userId);
        }
    }

    /** The presented token is unknown, of the wrong kind, expired, or already used (kept generic). */
    final class InvalidToken extends RuntimeException implements IamException {
        public InvalidToken() {
            super("This link is invalid or has expired");
        }
    }

    /**
     * The requested role change does not apply to the account's current role — a promotion of anyone who is
     * not a plain customer, or a demotion of anyone who is not an admin. Typed (rather than the aggregate's
     * own {@code IllegalStateException}) so an admin screen that is one click stale gets a clear 422 instead
     * of a 500.
     */
    final class RoleChangeNotAllowed extends RuntimeException implements IamException {
        private final Role currentRole;
        private final Role requestedRole;

        public RoleChangeNotAllowed(UUID userId, Role currentRole, Role requestedRole) {
            super("Cannot change user " + userId + " from " + currentRole + " to " + requestedRole);
            this.currentRole = currentRole;
            this.requestedRole = requestedRole;
        }

        /** The role the account actually holds. */
        public Role currentRole() {
            return currentRole;
        }

        /** The role that was asked for. */
        public Role requestedRole() {
            return requestedRole;
        }
    }

    /** A {@code SUPPLIER} promotion referenced a supplier that is unknown or not active. */
    final class SupplierNotEligible extends RuntimeException implements IamException {
        public SupplierNotEligible(UUID supplierId) {
            super("Supplier is not eligible (unknown or inactive): " + supplierId);
        }
    }

    /**
     * An OAuth sign-in could not complete because the upstream identity provider failed — the
     * authorization code was rejected, or the token / userinfo exchange errored or returned no usable
     * identity. Distinct from {@link InvalidCredentials} (a user-fixable bad password) because the fault
     * is the handshake with the provider, not the user's input.
     */
    final class IdentityProviderError extends RuntimeException implements IamException {
        public IdentityProviderError(String provider) {
            super("Could not complete sign-in with " + provider);
        }
    }

    /**
     * A provider identity is already a way into some account — the caller's own (linking twice) or
     * another's (the identity belongs to somebody). Either way the link cannot be made, and the two cases
     * are deliberately not distinguished to the caller: confirming that a Google identity exists on a
     * DIFFERENT account would leak who signs in how.
     */
    final class IdentityAlreadyLinked extends RuntimeException implements IamException {
        public IdentityAlreadyLinked() {
            super("This sign-in identity is already linked to an account");
        }
    }

    /** Unlinking was refused because it would leave the account with no way in at all. */
    final class LastSignInMethod extends RuntimeException implements IamException {
        public LastSignInMethod() {
            super("The last sign-in method cannot be removed");
        }
    }

    /**
     * A password operation was attempted on an account that has no password — it signs in through a
     * social provider (Google / Apple / Facebook). Only an email + password account owns a password to
     * change, so the request cannot apply to this account. Distinct from {@link InvalidCredentials}: the
     * caller did not get a password wrong, there is simply none to change.
     */
    final class NotAPasswordAccount extends RuntimeException implements IamException {
        public NotAPasswordAccount() {
            super("This account signs in with a social provider and has no password to change");
        }
    }
}