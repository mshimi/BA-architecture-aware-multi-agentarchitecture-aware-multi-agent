package com.example.demo.iam.internal.application;

import com.example.demo.iam.IamEvent;
import com.example.demo.iam.IamException;
import com.example.demo.iam.PasswordManagerUseCase;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.token.UserTokens;
import com.example.demo.iam.internal.domain.token.UserTokensRepository;
import com.example.demo.iam.internal.domain.user.Credential;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link PasswordManagerUseCase}. {@code Request} issues a {@code PASSWORD_RESET} token for an
 * email account and publishes {@code UserPasswordResetRequested} (a silent no-op for unknown / OAuth
 * accounts, to avoid leaking which addresses exist). {@code Confirm} consumes the reset token and sets the
 * new password. {@code Change} verifies the signed-in user's current password before setting the new one.
 *
 * <p>The token validation / throttle policy lives in the token domain ({@link Token#consume} and
 * {@link UserTokens#issue(Instant)}); password hashing stays in the application via the
 * {@link PasswordEncoder}, mirroring {@code AuthenticateUserHandler}.
 */
@UseCase
class PasswordManagerHandler implements PasswordManagerUseCase {

    private final UserRepository users;
    private final UserTokensRepository userTokens;
    private final TokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    PasswordManagerHandler(UserRepository users, UserTokensRepository userTokens, TokenRepository tokens,
                           PasswordEncoder passwordEncoder, ApplicationEventPublisher events, Clock clock) {
        this.users = users;
        this.userTokens = userTokens;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result<Void, IamException> execute(Command command) {
        return switch (command) {
            case Request c -> request(c);
            case Confirm c -> confirm(c);
            case Change c -> change(c);
        };
    }

    @Override
    @Transactional(readOnly = true)
    public boolean resetTokenUsable(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        Instant now = clock.instant();
        return tokens.findByRawToken(rawToken, TokenType.PASSWORD_RESET)
                .map(token -> token.usableAt(now))
                .orElse(false);
    }

    private Result<Void, IamException> request(Request command) {
        Instant now = clock.instant();
        users.findByEmail(command.email().value())
                .filter(User::hasPassword)
                .ifPresent(user -> {
                    UserTokens held = userTokens.load(user.id(), TokenType.PASSWORD_RESET, now);
                    held.issue(now).ifPresent(issued -> {
                        userTokens.save(held);
                        events.publishEvent(new IamEvent.UserPasswordResetRequested(
                                user.id(), command.email(), issued.rawValue(), issued.expiresAt()));
                    });
                });
        // Always succeed — an unknown / OAuth account is a silent no-op so the endpoint cannot be used
        // to probe which emails are registered.
        return Result.success(null);
    }

    private Result<Void, IamException> confirm(Confirm command) {
        Instant now = clock.instant();
        Optional<Token> found = tokens.findByRawToken(command.rawToken(), TokenType.PASSWORD_RESET);
        if (found.isEmpty() || !found.get().consume(command.rawToken(), now)) {
            return Result.failure(new IamException.InvalidToken());
        }
        Token token = found.get();
        tokens.save(token); // persist the single-use consumption

        return users.findById(token.userId())
                .<Result<Void, IamException>>map(user -> {
                    user.changePassword(passwordEncoder.encode(command.newPassword().value()), clock.instant());
                    users.save(user);
                    return Result.success(null);
                })
                .orElseGet(() -> Result.failure(new IamException.UserNotFound(token.userId())));
    }

    private Result<Void, IamException> change(Change command) {
        return users.findById(command.userId())
                .<Result<Void, IamException>>map(user -> {
                    if (!user.hasPassword()) {
                        // Only an email + password account has a password to change; a social (OAuth)
                        // account has none. Reported distinctly (not "invalid credentials") so the client
                        // can say *why* — there is nothing the user could type to make this succeed.
                        return Result.failure(new IamException.NotAPasswordAccount());
                    }
                    if (!matchesCurrentPassword(user, command.currentPassword())) {
                        return Result.failure(new IamException.InvalidCredentials());
                    }
                    user.changePassword(passwordEncoder.encode(command.newPassword().value()), clock.instant());
                    users.save(user);
                    return Result.success(null);
                })
                .orElseGet(() -> Result.failure(new IamException.UserNotFound(command.userId())));
    }

    private boolean matchesCurrentPassword(User user, UserPassword currentPassword) {
        return user.passwordCredential()
                .map(credential -> credential.passwordHash() != null
                        && passwordEncoder.matches(currentPassword.value(), credential.passwordHash()))
                .orElse(false);
    }
}