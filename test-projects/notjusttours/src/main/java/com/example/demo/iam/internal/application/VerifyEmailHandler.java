package com.example.demo.iam.internal.application;

import com.example.demo.iam.IamEvent;
import com.example.demo.iam.IamException;
import com.example.demo.iam.VerifyEmailUseCase;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.token.UserTokens;
import com.example.demo.iam.internal.domain.token.UserTokensRepository;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.iam.internal.infrastructure.VerificationAccountLock;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link VerifyEmailUseCase}. {@code Confirm} looks the token up by its raw value, consumes it
 * (single-use, must be an unexpired {@code EMAIL_VERIFICATION} token), and activates the pending user —
 * which publishes {@code UserEmailVerified} on save. {@code Resend} re-issues a token for a still-pending
 * account (silently no-op otherwise, to avoid leaking account existence).
 *
 * <p>The validation / throttle policy lives in the token domain ({@link Token#consume} and
 * {@link UserTokens#}); this handler only orchestrates the repositories and publishes the
 * notification request.
 */
@UseCase
class VerifyEmailHandler implements VerifyEmailUseCase {

    private final UserRepository users;
    private final UserTokensRepository userTokens;
    private final TokenRepository tokens;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final VerificationAccountLock accountLocks;

    VerifyEmailHandler(UserRepository users, UserTokensRepository userTokens, TokenRepository tokens,
                       ApplicationEventPublisher events, Clock clock,
                       VerificationAccountLock accountLocks) {
        this.users = users;
        this.userTokens = userTokens;
        this.tokens = tokens;
        this.events = events;
        this.clock = clock;
        this.accountLocks = accountLocks;
    }

    @Override
    @Transactional
    public Result<Void, IamException> execute(Command command) {
        return switch (command) {
            case Confirm c -> confirm(c);
            case Resend c -> issue(
                    accountLocks.lockPendingByEmail(c.email().value()), c.email());
            case IssueForRegistration c -> issue(
                    accountLocks.lockPendingById(c.userId(), c.email().value()), c.email());
        };
    }

    private Result<Void, IamException> confirm(Confirm command) {
        Instant now = clock.instant();
        Optional<Token> found = tokens.findByRawToken(command.rawToken(), TokenType.EMAIL_VERIFICATION);
        if (found.isEmpty() || !found.get().consume(command.rawToken(), now)) {
            return Result.failure(new IamException.InvalidToken());
        }
        Token token = found.get();
        tokens.save(token); // persist the single-use consumption

        return users.findById(token.userId())
                .<Result<Void, IamException>>map(user -> {
                    if (user.isPendingVerification()) {
                        user.verifyEmail(); // PENDING_VERIFICATION → ACTIVE, publishes UserEmailVerified on save
                        users.save(user);
                        revokeSiblingTokens(user.id(), now);
                        return Result.success(null);
                    }
                    if (user.isActive()) {
                        // Already verified — an older resend link consumed after the first one worked.
                        // The goal state holds, so confirming again is a harmless no-op, not a 500.
                        return Result.success(null);
                    }
                    // Suspended / deactivated / deleted: a verification link must never change those
                    // states (it is not a reinstatement channel), so the link simply reads as invalid.
                    return Result.failure(new IamException.InvalidToken());
                })
                .orElseGet(() -> Result.failure(new IamException.UserNotFound(token.userId())));
    }

    /** A successful confirmation closes the whole window: sibling links from earlier resends are voided. */
    private void revokeSiblingTokens(UUID userId, Instant now) {
        UserTokens held = userTokens.load(userId, TokenType.EMAIL_VERIFICATION, now);
        if (held.revokeAll(now) > 0) {
            userTokens.save(held);
        }
    }

    private Result<Void, IamException> issue(Optional<UUID> accountId, Email email) {
        accountId.ifPresent(id -> {
            Instant now = clock.instant();
            UserTokens held = userTokens.load(id, TokenType.EMAIL_VERIFICATION, now);
            held.issue(now).ifPresent(issued -> {
                userTokens.save(held);
                events.publishEvent(new IamEvent.UserAccountVerificationRequested(
                        id, email, issued.rawValue(), issued.expiresAt()));
            });
        });
        // Always succeed — a missing / already-active account is a silent no-op so the endpoint
        // cannot be used to probe which emails are registered.
        return Result.success(null);
    }
}
