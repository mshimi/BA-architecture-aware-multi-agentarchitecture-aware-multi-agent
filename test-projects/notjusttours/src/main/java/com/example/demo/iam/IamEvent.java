package com.example.demo.iam;

import com.example.demo.language.Language;
import com.example.demo.shared.inputs.Email;
import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code iam} module's {@code User} aggregate. Part of the module's
 * public API (module root, not {@code internal}) so other modules may react via
 * {@code @ApplicationModuleListener} — e.g. notifications sending a verification / welcome email, or an
 * audit log recording the change.
 *
 * <p>Most are published automatically by Spring Data when the aggregate is saved (the {@code User} extends
 * {@code AbstractAggregateRoot} and {@code registerEvent}s them) and mirror the
 * {@link com.example.demo.iam.internal.domain.user.UserState} lifecycle. The two mail-trigger events —
 * {@link UserAccountVerificationRequested} and {@link UserPasswordResetRequested} — are instead published
 * imperatively by the verification / password-reset handlers, because they carry the freshly-issued
 * <strong>raw</strong> token (iam persists only its hash) that the {@code notification} module needs to build the
 * link. iam owns them so no producer depends on {@code notification}.
 *
 * @see com.example.demo.iam.internal.domain.user.UserState
 */
public sealed interface IamEvent {

    /** The user the event concerns. */
    UUID userId();

    /** When the event occurred. */
    Instant occurredAt();

    /**
     * A new account was registered (email or OAuth).
     *
     * @param firstName            the name the account was registered under — carried so the {@code customer}
     *                             module can seed the new profile with it. {@code iam} stays the source of
     *                             truth for identity; a consumer's copy is a convenience for its own reads,
     *                             not a second authority. Null only on the constructors that predate this.
     * @param lastName             the surname, or {@code null} — a single-name account is legitimate, and
     *                             OAuth providers do not always split the name they hand back
     * @param requiresVerification whether the email address still needs confirming before sign-in
     *                             ({@code true} for email signups, {@code false} for OAuth, which the
     *                             provider has already vouched for) — a consumer reacts by issuing and
     *                             emailing a verification token
     * @param preferredLanguage    the language code the visitor had selected when signing up (storefront
     *                             locale), or {@code null} — carried as an opaque code so {@code iam} keeps
     *                             no dependency on the {@code language} module; the {@code customer} module
     *                             seeds the new profile with it
     * @param preferredCurrency    the currency code selected at sign-up, or {@code null} (same rationale)
     * @param signupSource         how they signed up — email + password, or which social provider. Lets a
     *                             consumer tell a password account from an OAuth one without asking
     *                             {@code iam}: it decides whether "reset your password" is even meaningful,
     *                             and it is the first thing support asks about a sign-in problem.
     */
    record UserRegistered(UUID userId, Email email, String firstName, String lastName, Role role,
                          boolean requiresVerification, Language preferredLanguage, String preferredCurrency,
                          SignupSource signupSource, Instant occurredAt)
            implements IamEvent {

        /** No name, source or signup-locale context (admin-created / tests). */
        public UserRegistered(UUID userId, Email email, Role role, boolean requiresVerification) {
            this(userId, email, null, null, role, requiresVerification, null, null, null, Instant.now());
        }

        /** Signup locale but no name or source (tests). */
        public UserRegistered(UUID userId, Email email, Role role, boolean requiresVerification,
                              Language preferredLanguage, String preferredCurrency) {
            this(userId, email, null, null, role, requiresVerification, preferredLanguage, preferredCurrency,
                    null, Instant.now());
        }

        /** Everything a registration knows, stamped now. */
        public UserRegistered(UUID userId, Email email, String firstName, String lastName, Role role,
                              boolean requiresVerification, Language preferredLanguage, String preferredCurrency,
                              SignupSource signupSource) {
            this(userId, email, firstName, lastName, role, requiresVerification, preferredLanguage,
                    preferredCurrency, signupSource, Instant.now());
        }
    }

    /**
     * A verification email was requested for a pending account — carries the <strong>raw</strong>, single-use token
     * (iam persists only its hash) so the {@code notification} module can build the verification link. Issued by the
     * email-verification handler on signup and on an explicit resend.
     *
     * @param rawToken  the secret to embed in the verification link
     * @param expiresAt when the token stops being valid
     */
    record UserAccountVerificationRequested(UUID userId, Email email, String rawToken, Instant expiresAt,
                                            Instant occurredAt) implements IamEvent {
        public UserAccountVerificationRequested(UUID userId, Email email, String rawToken, Instant expiresAt) {
            this(userId, email, rawToken, expiresAt, Instant.now());
        }
    }

    /** A pending email address was confirmed (PENDING_VERIFICATION → ACTIVE). */
    record UserEmailVerified(UUID userId, Instant occurredAt) implements IamEvent {
        public UserEmailVerified(UUID userId) {
            this(userId, Instant.now());
        }
    }

    /**
     * A forgotten-password reset was requested — carries the <strong>raw</strong>, single-use token (iam persists only
     * its hash) so the {@code notification} module can build the reset link. Issued by the password-reset handler.
     *
     * @param rawToken  the secret to embed in the reset link
     * @param expiresAt when the token stops being valid
     */
    record UserPasswordResetRequested(UUID userId, Email email, String rawToken, Instant expiresAt,
                                      Instant occurredAt) implements IamEvent {
        public UserPasswordResetRequested(UUID userId, Email email, String rawToken, Instant expiresAt) {
            this(userId, email, rawToken, expiresAt, Instant.now());
        }
    }

    /**
     * A signed-in customer asked to move their sign-in address — carries the <strong>raw</strong>,
     * single-use token (iam persists only its hash) so the email module can build the confirmation link,
     * which goes <strong>to the new address</strong>: the move only lands once that mailbox proves itself.
     * The email module also sends a plain notice to the account's current address (resolved at send time
     * through the user directory — this event deliberately carries only the new one).
     *
     * @param rawToken  the secret to embed in the confirmation link
     * @param expiresAt when the token stops being valid
     */
    record UserEmailChangeRequested(UUID userId, Email newEmail, String rawToken, Instant expiresAt,
                                    Instant occurredAt) implements IamEvent {
        public UserEmailChangeRequested(UUID userId, Email newEmail, String rawToken, Instant expiresAt) {
            this(userId, newEmail, rawToken, expiresAt, Instant.now());
        }
    }

    /**
     * The sign-in address moved — the new mailbox confirmed it. Every session was cut in the same act
     * (standing JWTs embed the old address). Consumed by the customer module, whose profile keeps a copy
     * of the address for its own reads.
     */
    record UserEmailChanged(UUID userId, String previousEmail, String newEmail, Instant occurredAt)
            implements IamEvent {
        public UserEmailChanged(UUID userId, String previousEmail, String newEmail) {
            this(userId, previousEmail, newEmail, Instant.now());
        }
    }

    /**
     * A federated way in was added to the account — the explicit, signed-in linking flow. Consumed by the
     * email module (the did-you-do-this courtesy to the account's mailbox).
     */
    record CredentialLinked(UUID userId, SignupSource source, Instant occurredAt) implements IamEvent {
        public CredentialLinked(UUID userId, SignupSource source) {
            this(userId, source, Instant.now());
        }
    }

    /** A federated way in was removed. Same consumer, same courtesy. */
    record CredentialUnlinked(UUID userId, SignupSource source, Instant occurredAt) implements IamEvent {
        public CredentialUnlinked(UUID userId, SignupSource source) {
            this(userId, source, Instant.now());
        }
    }

    /** The account's password was changed — via a forgotten-password reset or a signed-in change. */
    record UserPasswordChanged(UUID userId, Instant occurredAt) implements IamEvent {
        public UserPasswordChanged(UUID userId) {
            this(userId, Instant.now());
        }
    }

    /**
     * The account was promoted to a new {@link Role} (a customer made a supplier or an admin).
     *
     * @param newRole     the role the user now holds
     * @param supplierId  the linked supplier when promoted to {@link Role#SUPPLIER}, otherwise {@code null}
     */
    record UserRoleChanged(UUID userId, Role newRole, UUID supplierId, Instant occurredAt) implements IamEvent {
        public UserRoleChanged(UUID userId, Role newRole, UUID supplierId) {
            this(userId, newRole, supplierId, Instant.now());
        }
    }

    /** The account was temporarily disabled (ACTIVE → DEACTIVATED), with the reason recorded. */
    record UserDeactivated(UUID userId, String reason, Instant occurredAt) implements IamEvent {
        public UserDeactivated(UUID userId, String reason) {
            this(userId, reason, Instant.now());
        }
    }

    /** A disabled account was re-enabled (DEACTIVATED → ACTIVE). */
    record UserReactivated(UUID userId, Instant occurredAt) implements IamEvent {
        public UserReactivated(UUID userId) {
            this(userId, Instant.now());
        }
    }

    /** The account was removed by an administrator (→ SUSPENDED, reversible), with the reason recorded. */
    record UserSuspended(UUID userId, String reason, Instant occurredAt) implements IamEvent {
        public UserSuspended(UUID userId, String reason) {
            this(userId, reason, Instant.now());
        }
    }

    /** A suspended account was reinstated by an administrator (SUSPENDED → ACTIVE). */
    record UserReinstated(UUID userId, Instant occurredAt) implements IamEvent {
        public UserReinstated(UUID userId) {
            this(userId, Instant.now());
        }
    }

    /** The account was soft-deleted by the user themselves (→ DELETED, terminal). */
    record UserDeleted(UUID userId, Instant occurredAt) implements IamEvent {
        public UserDeleted(UUID userId) {
            this(userId, Instant.now());
        }
    }
}