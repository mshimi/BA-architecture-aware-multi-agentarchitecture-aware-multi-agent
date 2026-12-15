package com.example.demo.iam.internal.domain.user;

import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a platform identity/account. Ported from the Go {@code auth/domain.User}.
 *
 * <p>An admin is simply a {@code User} with {@link Role#ADMIN}. New accounts are created via the
 * {@link #registerWithEmail} / {@link #registerWithOAuth} factories. Owned associations (OAuth
 * {@code AuthProvider} links, 2FA backup codes, {@code TravelPreferences} /
 * {@code NotificationPreferences} value objects) are added with their own types as the module grows.
 */
@Entity
// "One account per provider identity" now lives where it can span users with several credentials each:
// ux_user_credentials_identity on the user_credentials child table (V20). The old partial unique on this
// table went with the proof columns it guarded.
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends AbstractAggregateRoot<User> {

    @Id
    private UUID id;

    /**
     * Optimistic lock — and, as importantly, the "is this new?" signal: a wrapper, because {@code null}
     * is what makes Spring Data PERSIST a fresh aggregate instead of MERGING it. Under merge, a
     * transient-born managed copy holds an untracked plain collection, and a credential removal then
     * never reaches the database (found the hard way: the unlink flushed nothing). Persist-on-new keeps
     * every managed instance's collections properly tracked.
     */
    @jakarta.persistence.Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** The account's email address (unique). */
    @Embedded
    private Email email;

    /** The user's first / last name. */
    @Embedded
    private UserName name;

    @Enumerated(EnumType.STRING)
    private Role role;

    /** Lifecycle state — gates whether the user may sign in (see {@link UserState}). */
    @Enumerated(EnumType.STRING)
    private UserState state;

    /**
     * How the account CAME TO BE — the historical fact, check-constrained, feeding downstream semantics
     * (the customer profile's "may the contact address change here" rule). Linking later ways in never
     * rewrites it.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "signup_source")
    private SignupSource signupSource;

    /**
     * Every way the user can authenticate — one {@code user_credentials} row each. Mapped directly on the
     * aggregate (not through an embeddable) because Hibernate does not honour {@code orphanRemoval} through
     * an embedded component; {@link #credentials()} wraps this live list in the {@link Credentials} surface.
     */
    @jakarta.persistence.OneToMany(mappedBy = "user", cascade = jakarta.persistence.CascadeType.ALL,
            orphanRemoval = true)
    private java.util.List<UserCredential> credentialItems = new java.util.ArrayList<>();

    /** Who created the account (self / admin). */
    @Enumerated(EnumType.STRING)
    private SignupInitiator signupInitiator;

    /** The supplier this account is linked to once promoted to {@link Role#SUPPLIER}; null otherwise. */
    @Column(name = "supplier_id")
    private UUID supplierId;

    /** Consecutive wrong passwords since the last successful sign-in — the lockout counter. */
    @Column(name = "failed_logins", nullable = false)
    private int failedLogins;

    /** Until when password sign-in is refused after too many failures; {@code null} = not locked. */
    @Column(name = "locked_until")
    private Instant lockedUntil;

    /**
     * Tokens whose session began before this moment are dead — the revocation cut. {@code null} means no
     * session was ever ended. Bumped by {@link #endAllSessions}; read per request by the token validator.
     */
    @Column(name = "sessions_not_before")
    private Instant sessionsNotBefore;

    /**
     * The address an email change is waiting to move to; {@code null} = nothing pending. Sign-in is
     * untouched until {@link #applyEmailChange} lands the move — the NEW mailbox must prove itself first.
     */
    @Column(name = "pending_email")
    private String pendingEmail;


    /**
     * Register a self-service account with email + password. Starts in
     * {@link UserState#PENDING_VERIFICATION} (the email must be confirmed before sign-in).
     *
     * @param passwordHash the already-hashed password (bcrypt) — the aggregate never sees the plaintext
     */
    public static User registerWithEmail(Email email, UserName name, String passwordHash) {
        return registerWithEmail(email, name, passwordHash, null, null);
    }

    /**
     * Register a self-service email account, capturing the storefront locale (language / currency codes)
     * the visitor had selected at sign-up so the {@code customer} profile can be seeded with it. Either
     * code may be {@code null}.
     */
    public static User registerWithEmail(Email email, UserName name, String passwordHash,
                                         Language preferredLanguage, String preferredCurrency) {
        return create(email, name, Credential.emailPassword(passwordHash), SignupInitiator.SELF,
                preferredLanguage, preferredCurrency);
    }

    /**
     * Register (or, on first sign-in, materialise) a self-service account from a verified OAuth
     * identity. Starts {@link UserState#ACTIVE} — the provider vouches for the email.
     *
     * @param providerUserId    the provider subject ("sub") from the OAuth payload
     * @param preferredLanguage the storefront language they signed up in, or {@code null} when unknown. The
     *                          provider never tells us this — it comes from the request that started the flow —
     *                          so without it a social sign-up would land on a profile with no language at all.
     */
    public static User registerWithOAuth(SignupSource source, String providerUserId, Email email, UserName name,
                                         Language preferredLanguage) {
        Credential credential = Credential.oauth(source, providerUserId, email.value(), name.displayName());
        return create(email, name, credential, SignupInitiator.SELF, preferredLanguage, null);
    }

    /** Register from a verified OAuth identity with no signup-locale context. */
    public static User registerWithOAuth(SignupSource source, String providerUserId, Email email, UserName name) {
        return registerWithOAuth(source, providerUserId, email, name, null);
    }

    /**
     * Provision the platform's bootstrap administrator (the startup seeder). Starts {@link UserState#ACTIVE}
     * with {@link Role#ADMIN} outright — the credentials come from the environment, so there is no inbox to
     * confirm and no customer to provision. The registered event says exactly that ({@code role = ADMIN},
     * {@code requiresVerification = false}), which is what makes the verification-mail issuer and the
     * customer-profile listener both skip it.
     *
     * @param passwordHash the already-hashed password (bcrypt) — the aggregate never sees the plaintext
     */
    public static User provisionAdmin(Email email, UserName name, String passwordHash) {
        User user = new User();
        user.id = UUID.randomUUID();
        user.email = email;
        user.name = name;
        user.role = Role.ADMIN;
        user.state = UserState.ACTIVE;
        user.signupSource = SignupSource.EMAIL;
        user.credentialItems.add(UserCredential.of(user, Credential.emailPassword(passwordHash), null));
        user.signupInitiator = SignupInitiator.ADMIN;
        user.registerEvent(adminRegistered(user));
        return user;
    }

    /**
     * Invite a new administrator: an {@link UserState#ACTIVE} {@link Role#ADMIN} account that has <strong>no
     * usable password yet</strong> — the invitee sets one through the password-reset flow the inviting use case
     * kicks off right after this. Until then a sign-in is refused (a null hash never verifies), which is the
     * point: nobody, including the inviting admin, knows the password.
     *
     * <p>Distinct from {@link #provisionAdmin}: that one takes a hash from the environment for the bootstrap
     * account; this one deliberately takes none.
     */
    public static User inviteAdmin(Email email, UserName name) {
        User user = new User();
        user.id = UUID.randomUUID();
        user.email = email;
        user.name = name;
        user.role = Role.ADMIN;
        user.state = UserState.ACTIVE;
        user.signupSource = SignupSource.EMAIL;
        user.credentialItems.add(UserCredential.of(user, Credential.emailPassword(null), null));
        user.signupInitiator = SignupInitiator.ADMIN;
        user.registerEvent(adminRegistered(user));
        return user;
    }

    /**
     * The registration event of an admin account: {@code role = ADMIN}, {@code requiresVerification = false} —
     * what makes the verification-mail issuer and the customer-profile listener both skip it — with the names
     * carried, so the {@code admin} module's own listener can copy them onto its record.
     */
    private static IamEvent.UserRegistered adminRegistered(User user) {
        return new IamEvent.UserRegistered(
                user.id, new com.example.demo.shared.inputs.Email(user.email.value()),
                user.name.firstName(), user.name.lastName(), Role.ADMIN, false, null, null,
                SignupSource.EMAIL);
    }

    private static User create(Email email, UserName name, Credential credential, SignupInitiator initiator,
                               Language preferredLanguage, String preferredCurrency) {
        User user = new User();
        user.id = UUID.randomUUID();
        user.email = email;
        user.name = name;
        user.role = Role.CUSTOMER;
        user.state = UserState.initialFor(credential.source());
        user.signupSource = credential.source();
        user.credentialItems.add(UserCredential.of(user, credential, null));
        user.signupInitiator = initiator;
        user.registerEvent(new IamEvent.UserRegistered(
                user.id, new com.example.demo.shared.inputs.Email(email.value()),
                name.firstName(), name.lastName(), user.role,
                user.state.isPendingVerification(), preferredLanguage, preferredCurrency,
                credential.source()));
        return user;
    }

    /** Confirm this account's pending email address (PENDING_VERIFICATION → ACTIVE). */
    public void verifyEmail() {
        this.state = this.state.verifyEmail();
        registerEvent(new IamEvent.UserEmailVerified(id));
    }

    /**
     * Set a new password (the forgotten-password reset or a signed-in change). The hash is computed by
     * the application (bcrypt) — the aggregate never sees the plaintext.
     *
     * @throws IllegalStateException if this is an OAuth account (it has no password)
     */
    public void changePassword(String newPasswordHash, Instant now) {
        credentials().replacePasswordHash(newPasswordHash);
        // Whoever else holds a session lost the right to it the moment the password changed — including
        // whoever prompted the change. One re-login is the price of knowing the old sessions are dead.
        endAllSessions(now);
        registerEvent(new IamEvent.UserPasswordChanged(id));
    }

    /**
     * Add a federated way into this account — the explicit, signed-in linking flow (never automatic; the
     * caller has already exchanged a fresh authorization code, so possession of the provider identity is
     * proven). Registers {@link IamEvent.CredentialLinked}.
     *
     * @return false when this provider is already on the account (nothing added, nothing announced)
     */
    public boolean linkCredential(Credential oauthCredential, Instant now) {
        if (oauthCredential.source() == SignupSource.EMAIL) {
            throw new IllegalArgumentException("a password is not linked; it is set through its own flow");
        }
        if (!credentials().link(oauthCredential, now)) {
            return false;
        }
        registerEvent(new IamEvent.CredentialLinked(id, oauthCredential.source()));
        return true;
    }

    /**
     * Remove a federated way in. Registers {@link IamEvent.CredentialUnlinked} when something was removed.
     *
     * @return false when no such credential exists on the account
     * @throws IllegalStateException when it is the last sign-in method — the lockout guard
     */
    public boolean unlinkCredential(SignupSource source, Instant now) {
        if (source == SignupSource.EMAIL) {
            throw new IllegalArgumentException("a password is not unlinked; this platform does not remove it");
        }
        if (!credentials().unlink(source)) {
            return false;
        }
        registerEvent(new IamEvent.CredentialUnlinked(id, source));
        return true;
    }

    /**
     * Begin moving the sign-in address: remember where the account wants to go. Nothing about sign-in
     * changes here — the move lands only when {@link #applyEmailChange} consumes the confirmation the NEW
     * mailbox receives. A second request simply overwrites the pending address, so only the latest ask can
     * land; asking for the address the account already has clears any pending move instead (there is
     * nothing to confirm).
     *
     * @return whether a move is now pending (false = the "asked for their own address" no-op)
     * @throws com.example.demo.iam.IamException.NotAPasswordAccount for OAuth accounts — their address is a
     *         contact detail, and the customer profile owns that change
     */
    public boolean requestEmailChange(Email newEmail) {
        if (credentialItems == null || !credentials().hasPassword()) {
            throw new com.example.demo.iam.IamException.NotAPasswordAccount();
        }
        if (email.equals(newEmail)) {
            this.pendingEmail = null;
            return false;
        }
        this.pendingEmail = newEmail.value();
        return true;
    }

    /**
     * Land a confirmed email change: the pending address becomes the sign-in address, and every session is
     * cut — standing JWTs embed the old address, so the cut is correctness, not just hygiene. Publishes
     * {@link IamEvent.UserEmailChanged}. Returns {@code false} without moving anything when nothing is
     * pending, or when the account is no longer {@link UserState#ACTIVE} — a suspended or deactivated
     * account must not complete a move that was asked for while it still could.
     */
    public boolean applyEmailChange(Instant now) {
        if (pendingEmail == null || state != UserState.ACTIVE) {
            return false;
        }
        String previous = email.value();
        Email moved = new Email(pendingEmail);
        this.email = moved;
        this.pendingEmail = null;
        endAllSessions(now);
        registerEvent(new IamEvent.UserEmailChanged(id, previous, moved.value()));
        return true;
    }

    /** Drop a pending move without applying it — the confirm-time uniqueness race, or a cleanup. */
    public void abandonEmailChange() {
        this.pendingEmail = null;
    }

    /** The address a change is waiting to move to; {@code null} = none pending. */
    public String pendingEmail() {
        return pendingEmail;
    }

    /**
     * Promote this customer to {@link Role#SUPPLIER}, linking them to {@code supplierId}.
     *
     * @throws IllegalStateException if the account is not currently a {@link Role#CUSTOMER}
     */
    public void makeSupplier(UUID supplierId) {
        promoteFromCustomer(Role.SUPPLIER);
        this.supplierId = supplierId;
        registerEvent(new IamEvent.UserRoleChanged(id, Role.SUPPLIER, supplierId));
    }

    /**
     * Promote this customer to {@link Role#ADMIN}.
     *
     * @throws IllegalStateException if the account is not currently a {@link Role#CUSTOMER}
     */
    public void makeAdmin() {
        promoteFromCustomer(Role.ADMIN);
        registerEvent(new IamEvent.UserRoleChanged(id, Role.ADMIN, null));
    }

    /**
     * Take an administrator's role away — back to a plain {@link Role#CUSTOMER}. The account keeps working
     * (a promoted customer keeps their bookings and their sign-in); only the role, and with it every
     * {@code /api/admin/**} door, goes. The mirror of {@link #makeAdmin}. Ending the sessions that still carry
     * {@code ROLE_ADMIN} is the caller's job ({@code SessionRevocation}), as it is for a promotion.
     *
     * @throws IllegalStateException if the account is not currently an {@link Role#ADMIN}
     */
    public void demoteToCustomer() {
        if (this.role != Role.ADMIN) {
            throw new IllegalStateException("only an admin can be demoted; current role: " + this.role);
        }
        this.role = Role.CUSTOMER;
        registerEvent(new IamEvent.UserRoleChanged(id, Role.CUSTOMER, null));
    }

    /** Promotions apply only to a plain customer — any other role is a rejected change. */
    private void promoteFromCustomer(Role newRole) {
        if (this.role != Role.CUSTOMER) {
            throw new IllegalStateException("only a customer can be promoted; current role: " + this.role);
        }
        this.role = newRole;
    }

    /** Temporarily disable this account (ACTIVE → DEACTIVATED). Outstanding sessions die with it. */
    public void deactivate(String reason, Instant now) {
        this.state = this.state.deactivate();
        endAllSessions(now);
        registerEvent(new IamEvent.UserDeactivated(id, reason));
    }

    /** Re-enable a disabled account (DEACTIVATED → ACTIVE). */
    public void reactivate() {
        this.state = this.state.reactivate();
        registerEvent(new IamEvent.UserReactivated(id));
    }

    /** Admin removal of this account (→ SUSPENDED, reversible). Outstanding sessions die with it. */
    public void suspend(String reason, Instant now) {
        this.state = this.state.suspend();
        endAllSessions(now);
        registerEvent(new IamEvent.UserSuspended(id, reason));
    }

    /** Admin reinstatement of a suspended account (SUSPENDED → ACTIVE). */
    public void reinstate() {
        this.state = this.state.reinstate();
        registerEvent(new IamEvent.UserReinstated(id));
    }

    /**
     * Soft-delete this account by the user themselves (→ DELETED, terminal). Outstanding sessions die with
     * it, and the row keeps only what cannot identify anyone: the email is tombstoned (freeing the address
     * for re-registration), the name is blanked, and the credential loses its hash and every provider
     * detail. The id stays — bookings and money records reference it, and an id names nobody by itself.
     * {@code UserDeleted} then fans out so the other modules erase THEIR copies (the customer profile
     * first — see the customer module's listener).
     */
    public void delete(Instant now) {
        this.state = this.state.delete();
        this.email = this.email.tombstonedFor(id); // free the original address for re-registration
        this.name = UserName.of(com.example.demo.shared.inputs.UserName.of("Deleted", "user"));
        // Every credential row goes — the account can neither authenticate nor identify anyone
        // afterwards. signupSource stays: how the account came to be is a fact, not PII.
        credentials().scrub();
        endAllSessions(now);
        registerEvent(new IamEvent.UserDeleted(id));
    }

    public UUID id() {
        return id;
    }

    public Email email() {
        return email;
    }

    public UserName name() {
        return name;
    }

    public Role role() {
        return role;
    }

    /** The linked supplier once promoted to {@link Role#SUPPLIER}; {@code null} for other roles. */
    public UUID supplierId() {
        return supplierId;
    }

    /** Whether this account is allowed to sign in (delegates to its {@link UserState}). */
    public boolean canAuthenticate() {
        return state.canAuthenticate();
    }

    /** Whether this account still awaits its email confirmation (delegates to its {@link UserState}). */
    public boolean isPendingVerification() {
        return state.isPendingVerification();
    }

    /** Whether this account is verified and enabled (delegates to its {@link UserState}). */
    public boolean isActive() {
        return state.isActive();
    }

    /** How the account came to be — never rewritten by later links. */
    public SignupSource signupSource() {
        return signupSource;
    }

    /** Every way in, oldest first. */
    public Credentials credentials() {
        return new Credentials(this, credentialItems);
    }

    /** The EMAIL credential, if the account has one — its hash may still be null (an invited admin). */
    public java.util.Optional<Credential> passwordCredential() {
        return credentials().password();
    }

    /** Whether an EMAIL credential exists at all — the "is this a password account" question. */
    public boolean hasPassword() {
        return credentials().hasPassword();
    }

    // ── failed-login lockout ─────────────────────────────────────────────────────────────────────

    /** The fifth consecutive wrong password locks the account. */
    private static final int MAX_FAILED_LOGINS = 5;

    /** How long a lock holds. Short on purpose: it defeats an online guesser, not a forgetful owner. */
    private static final Duration LOCKOUT = Duration.ofMinutes(15);

    /** Whether password sign-in is currently refused because of too many failures. */
    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /** When the current lock lifts — only meaningful while {@link #isLockedAt} is true. */
    public Instant lockedUntil() {
        return lockedUntil;
    }

    /**
     * One more wrong password. The {@value #MAX_FAILED_LOGINS}th in a row locks the account for
     * {@code 15} minutes; the counter restarts when the lock lifts, so an expired lock grants a fresh
     * window rather than an instant re-lock on the next typo. Attempts made WHILE locked are refused
     * upstream and deliberately do not extend the lock — an attacker hammering a locked account must
     * not be able to lock the owner out forever.
     */
    public void recordFailedLogin(Instant now) {
        if (isLockedAt(now)) {
            return;
        }
        failedLogins++;
        if (failedLogins >= MAX_FAILED_LOGINS) {
            lockedUntil = now.plus(LOCKOUT);
            failedLogins = 0;
        }
    }

    /** A correct password on an account allowed to sign in clears the slate. */
    public void recordSuccessfulLogin() {
        failedLogins = 0;
        lockedUntil = null;
    }

    // ── session revocation ───────────────────────────────────────────────────────────────────────

    /**
     * End every session this account holds, everywhere: tokens whose session started before {@code now}
     * stop validating on their next request. New sign-ins mint sessions that start after the cut and are
     * untouched. Called on logout, password change, and every disabling state move.
     */
    public void endAllSessions(Instant now) {
        this.sessionsNotBefore = now;
    }

    /** The revocation cut — sessions started before this are dead. {@code null} = never cut. */
    public Instant sessionsNotBefore() {
        return sessionsNotBefore;
    }
}