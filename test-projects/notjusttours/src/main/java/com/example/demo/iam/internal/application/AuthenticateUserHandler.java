package com.example.demo.iam.internal.application;

import com.example.demo.iam.AuthenticateUserUseCase;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.IamException;
import com.example.demo.iam.internal.domain.user.Credential;
import com.example.demo.iam.internal.domain.user.Email;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserName;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.language.Language;
import com.example.demo.iam.internal.application.OAuthIdentityClient.OAuthIdentity;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link AuthenticateUserUseCase}. Email registration hashes the password and creates a
 * {@code User} (publishing {@code UserRegistered} on save); email login looks the account up and
 * verifies the password + lifecycle state. OAuth (Google / Apple / Facebook) exchanges the authorization
 * code via the {@link OAuthIdentityClient} port, then find-or-creates the account from the verified
 * identity.
 */
@UseCase
class AuthenticateUserHandler implements AuthenticateUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(AuthenticateUserHandler.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final OAuthIdentityClient oauthClient;
    private final Clock clock;

    /**
     * A real hash of a value nobody can type (it is discarded), matched against when the EMAIL is unknown —
     * so "no such account" costs the same bcrypt work as "wrong password" and the response time stops
     * answering which of the two it was.
     */
    private final String timingMaskHash;

    AuthenticateUserHandler(UserRepository users, PasswordEncoder passwordEncoder, OAuthIdentityClient oauthClient,
            Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.oauthClient = oauthClient;
        this.clock = clock;
        this.timingMaskHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Override
    @Transactional
    public Result<AuthenticatedUser, IamException> execute(Command command) {
        return switch (command) {
            case RegisterWithEmail c -> registerWithEmail(c);
            case WithEmail c -> loginWithEmail(c);
            case WithGoogle c -> authenticateWithOAuth(SignupSource.GOOGLE, c.authorizationCode(),
                    c.preferredLanguage());
            case WithApple c -> authenticateWithOAuth(SignupSource.APPLE, c.authorizationCode(),
                    c.preferredLanguage());
            case WithFacebook c -> authenticateWithOAuth(SignupSource.FACEBOOK, c.authorizationCode(),
                    c.preferredLanguage());
        };
    }

    private Result<AuthenticatedUser, IamException> registerWithEmail(RegisterWithEmail command) {
        if (users.existsByEmail(command.email().value())) {
            return Result.failure(new IamException.EmailAlreadyRegistered(command.email()));
        }
        String passwordHash = passwordEncoder.encode(command.rawPassword().value());
        User user = User.registerWithEmail(
                Email.of(command.email()), UserName.of(command.userName()), passwordHash,
                command.preferredLanguage(), command.preferredCurrency());
        users.save(user);
        return Result.success(authenticated(user, true));
    }

    private Result<AuthenticatedUser, IamException> loginWithEmail(WithEmail command) {
        return users.findByEmail(command.email().value())
                .map(user -> verify(user, command.rawPassword()))
                .orElseGet(() -> {
                    // Burn the same bcrypt work an existing account would cost — see timingMaskHash.
                    passwordEncoder.matches(command.rawPassword().value(), timingMaskHash);
                    return Result.failure(new IamException.InvalidCredentials());
                });
    }

    /**
     * Find-or-create from a verified OAuth identity: the provider {@code sub} is the lookup key, so a
     * returning user signs in and a first-time user is registered ({@code ACTIVE} — the provider vouches
     * for the email). A returning account that is no longer {@code ACTIVE} is rejected, and an email that
     * already belongs to a different account is reported as a conflict (no silent account linking yet).
     *
     * <p>{@code preferredLanguage} is applied only on the branch that registers: a returning user already has
     * a profile with the language they chose, and the header on today's request must not quietly overwrite it.
     */
    private Result<AuthenticatedUser, IamException> authenticateWithOAuth(SignupSource provider,
            String authorizationCode, Language preferredLanguage) {
        OAuthIdentity identity;
        try {
            identity = oauthClient.exchange(provider, authorizationCode);
        } catch (RuntimeException ex) {
            // The caller only ever sees the opaque IDENTITY_PROVIDER_ERROR (the root cause may carry
            // provider secrets or codes) — this log line is the sole diagnostic for a failed exchange.
            log.warn("OAuth code exchange with {} failed", provider, ex);
            return Result.failure(new IamException.IdentityProviderError(provider.name()));
        }
        if (identity == null || identity.providerUserId() == null || identity.email() == null
                || identity.email().isBlank()) {
            log.warn("OAuth exchange with {} returned an incomplete identity (missing subject or email)", provider);
            return Result.failure(new IamException.IdentityProviderError(provider.name()));
        }

        var existing = users.findByProviderUserId(provider, identity.providerUserId());
        if (existing.isPresent()) {
            User user = existing.get();
            if (!user.canAuthenticate()) {
                return Result.failure(new IamException.AccountInactive());
            }
            return Result.success(authenticated(user, false));
        }

        var email = new com.example.demo.shared.inputs.Email(identity.email());
        if (users.existsByEmail(email.value())) {
            // The email is taken via another provider / a password account — deliberately NOT auto-linked:
            // a provider vouching for the address today does not prove the account's owner asked to be
            // reachable this way. The remedy exists since 2026-09-06: sign in the usual way and link the
            // provider explicitly (ManageCredentialsUseCase) — after which this branch is never reached,
            // because the subject resolves the account above.
            return Result.failure(new IamException.EmailAlreadyRegistered(email));
        }

        User user = User.registerWithOAuth(provider, identity.providerUserId(), Email.of(email),
                displayName(identity), preferredLanguage);
        users.save(user);
        return Result.success(authenticated(user, true));
    }

    /** Provider display name, falling back to the email local-part when the provider omits a name. */
    private static UserName displayName(OAuthIdentity identity) {
        String name = identity.displayName();
        if (name == null || name.isBlank()) {
            name = identity.email().substring(0, identity.email().indexOf('@'));
        }
        return UserName.of(com.example.demo.shared.inputs.UserName.of(name));
    }

    private Result<AuthenticatedUser, IamException> verify(User user, UserPassword rawPassword) {
        Instant now = clock.instant();
        if (user.isLockedAt(now)) {
            // Refused BEFORE the password check, so a locked answer never says whether the guess was right.
            // The bcrypt work is still burned to keep the locked and unlocked timings alike.
            passwordEncoder.matches(rawPassword.value(), timingMaskHash);
            return Result.failure(new IamException.AccountLocked());
        }

        boolean passwordMatches = user.passwordCredential()
                .map(credential -> credential.passwordHash() != null
                        && passwordEncoder.matches(rawPassword.value(), credential.passwordHash()))
                .orElse(false);
        if (!passwordMatches) {
            // Counted and persisted: the transaction commits on a Result.failure (no exception is thrown),
            // which is exactly what lets the lockout counter survive the failed attempt.
            user.recordFailedLogin(now);
            users.save(user);
            // Generic on purpose — never reveal whether it was the email or the password that was wrong.
            return Result.failure(new IamException.InvalidCredentials());
        }
        if (!user.canAuthenticate()) {
            // Reached only AFTER the password matched, so telling verification apart from deactivation
            // reveals nothing to a guesser — and lets the client offer a "resend verification" way out.
            return Result.failure(user.isPendingVerification()
                    ? new IamException.EmailNotVerified()
                    : new IamException.AccountInactive());
        }

        user.recordSuccessfulLogin();
        users.save(user);
        return Result.success(authenticated(user, false));
    }

    private AuthenticatedUser authenticated(User user, boolean newlyRegistered) {
        return new AuthenticatedUser(
                user.id(),
                new com.example.demo.shared.inputs.Email(user.email().value()),
                user.name().displayName(),
                user.role(),
                user.supplierId(),
                newlyRegistered,
                // A just-registered email account is PENDING_VERIFICATION: it is described here so the
                // channel can report the signup, but it may not be given a session until it is confirmed.
                user.canAuthenticate());
    }
}