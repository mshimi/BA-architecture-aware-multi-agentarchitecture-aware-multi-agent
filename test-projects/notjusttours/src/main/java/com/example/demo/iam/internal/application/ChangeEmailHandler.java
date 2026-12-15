package com.example.demo.iam.internal.application;

import com.example.demo.iam.ChangeEmailUseCase;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.IamException;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.token.UserTokens;
import com.example.demo.iam.internal.domain.token.UserTokensRepository;
import com.example.demo.iam.internal.domain.user.Credential;
import com.example.demo.iam.internal.domain.user.Email;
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
 * Implements {@link ChangeEmailUseCase} — the same orchestration shape as {@link PasswordManagerHandler},
 * because the two flows are siblings: a credential-adjacent change proven twice, once by the current
 * password (request) and once by possession of the mailbox (confirm).
 *
 * <p>Taken addresses answer 409 up front, per the registration endpoint's recorded W11 verdict: an honest
 * conflict on a rate-limited endpoint beats a blind success plus a warning mail. The confirm side
 * re-checks — a registration may have raced the 24-hour window — and refuses loudly, clearing the pending
 * ask so the account is not left pointing at an address it can never have.
 */
@UseCase
class ChangeEmailHandler implements ChangeEmailUseCase {

    private final UserRepository users;
    private final UserTokensRepository userTokens;
    private final TokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ChangeEmailHandler(UserRepository users, UserTokensRepository userTokens, TokenRepository tokens,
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
        };
    }

    private Result<Void, IamException> request(Request command) {
        Instant now = clock.instant();
        return users.findById(command.userId())
                .<Result<Void, IamException>>map(user -> {
                    if (!user.hasPassword()) {
                        return Result.failure(new IamException.NotAPasswordAccount());
                    }
                    if (!matchesCurrentPassword(user, command.currentPassword())) {
                        return Result.failure(new IamException.InvalidCredentials());
                    }
                    Email target = Email.of(command.newEmail());
                    if (!user.email().equals(target) && users.existsByEmail(target.value())) {
                        return Result.failure(new IamException.EmailAlreadyRegistered(command.newEmail()));
                    }
                    boolean pending = user.requestEmailChange(target);
                    users.save(user);
                    if (pending) {
                        // Throttled by the token domain like every reset: over the cap, nothing is issued
                        // and nothing is sent — the pending address stands, and a later retry mails it.
                        UserTokens held = userTokens.load(user.id(), TokenType.EMAIL_CHANGE, now);
                        held.issue(now).ifPresent(issued -> {
                            userTokens.save(held);
                            events.publishEvent(new IamEvent.UserEmailChangeRequested(
                                    user.id(), command.newEmail(), issued.rawValue(), issued.expiresAt()));
                        });
                    }
                    return Result.success(null);
                })
                .orElseGet(() -> Result.failure(new IamException.UserNotFound(command.userId())));
    }

    private Result<Void, IamException> confirm(Confirm command) {
        Instant now = clock.instant();
        Optional<Token> found = tokens.findByRawToken(command.rawToken(), TokenType.EMAIL_CHANGE);
        if (found.isEmpty() || !found.get().consume(command.rawToken(), now)) {
            return Result.failure(new IamException.InvalidToken());
        }
        Token token = found.get();
        tokens.save(token); // persist the single-use consumption

        return users.findById(token.userId())
                .<Result<Void, IamException>>map(user -> {
                    String pending = user.pendingEmail();
                    if (pending == null) {
                        // The ask was replaced or already applied — this link confirms nothing anymore.
                        return Result.failure(new IamException.InvalidToken());
                    }
                    if (users.existsByEmail(pending)) {
                        // A registration took the address inside the token's window. Clear the ask —
                        // the account must not stay pointed at an address it can never have.
                        user.abandonEmailChange();
                        users.save(user);
                        return Result.failure(new IamException.EmailAlreadyRegistered(
                                new com.example.demo.shared.inputs.Email(pending)));
                    }
                    if (!user.applyEmailChange(now)) {
                        return Result.failure(new IamException.AccountInactive());
                    }
                    users.save(user);
                    return Result.success(null);
                })
                .orElseGet(() -> Result.failure(new IamException.UserNotFound(token.userId())));
    }

    private boolean matchesCurrentPassword(User user, UserPassword currentPassword) {
        return user.passwordCredential()
                .map(credential -> credential.passwordHash() != null
                        && passwordEncoder.matches(currentPassword.value(), credential.passwordHash()))
                .orElse(false);
    }
}
