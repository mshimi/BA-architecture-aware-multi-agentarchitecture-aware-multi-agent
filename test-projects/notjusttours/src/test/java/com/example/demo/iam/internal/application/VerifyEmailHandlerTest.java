package com.example.demo.iam.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.iam.IamException;
import com.example.demo.iam.VerifyEmailUseCase.Confirm;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.token.UserTokens;
import com.example.demo.iam.internal.domain.token.UserTokensRepository;
import com.example.demo.iam.internal.domain.user.Email;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserName;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.iam.internal.infrastructure.VerificationAccountLock;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * {@code Confirm} is state-aware: it activates a pending account (and closes the sibling-link window), is a
 * harmless no-op when the account is already active (a leftover resend link must not 500), and refuses to
 * touch a suspended account — a verification link is not a reinstatement channel.
 */
class VerifyEmailHandlerTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserTokensRepository userTokens = mock(UserTokensRepository.class);
    private final TokenRepository tokens = mock(TokenRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-26T12:00:00Z"), ZoneOffset.UTC);

    private final VerificationAccountLock accountLocks = mock(VerificationAccountLock.class);
    private final VerifyEmailHandler handler =
            new VerifyEmailHandler(users, userTokens, tokens, events, clock, accountLocks);

    private User pendingUser() {
        return User.registerWithEmail(new Email("ada@example.com"), new UserName("Ada", "Lovelace"), "hash");
    }

    /** A real issued token whose raw value we keep, wired into the mock repos for {@code user}. */
    private String tokenFor(User user) {
        Token.Issued issued = Token.issue(user.id(), TokenType.EMAIL_VERIFICATION, Duration.ofHours(24), java.time.Instant.now());
        when(tokens.findByRawToken(issued.rawValue(), TokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.of(issued.token()));
        when(users.findById(user.id())).thenReturn(Optional.of(user));
        return issued.rawValue();
    }

    @Test
    void confirmActivatesAPendingAccountAndClosesTheSiblingWindow() {
        User user = pendingUser();
        String raw = tokenFor(user);
        Token.Issued sibling = Token.issue(user.id(), TokenType.EMAIL_VERIFICATION, Duration.ofHours(24), java.time.Instant.now());
        UserTokens held = UserTokens.reconstitute(user.id(), TokenType.EMAIL_VERIFICATION, List.of(sibling.token()));
        when(userTokens.load(eq(user.id()), eq(TokenType.EMAIL_VERIFICATION), any(Instant.class))).thenReturn(held);

        var result = handler.execute(new Confirm(raw));

        assertThat(result.isSuccess()).isTrue();
        assertThat(user.isActive()).isTrue();
        verify(users).save(user);
        verify(userTokens).save(held); // the sibling link was revoked and persisted
        assertThat(sibling.token().consume(sibling.rawValue(), clock.instant()))
                .as("a revoked sibling link must no longer be consumable").isFalse();
    }

    @Test
    void aSecondLinkAfterActivationIsAHarmlessNoOpNotA500() {
        User user = pendingUser();
        user.verifyEmail(); // already confirmed via the first link
        String raw = tokenFor(user);

        var result = handler.execute(new Confirm(raw));

        assertThat(result.isSuccess()).isTrue();
        verify(users, never()).save(any());
    }

    @Test
    void aVerificationLinkMustNotLiftASuspension() {
        User user = pendingUser();
        user.suspend("fraud review", java.time.Instant.now());
        String raw = tokenFor(user);

        var result = handler.execute(new Confirm(raw));

        assertThat(result).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, IamException>) result).error())
                .isInstanceOf(IamException.InvalidToken.class);
        assertThat(user.isActive()).isFalse();
        verify(users, never()).save(any());
    }

    @Test
    void anUnknownOrExpiredTokenReadsAsInvalid() {
        when(tokens.findByRawToken("nope", TokenType.EMAIL_VERIFICATION)).thenReturn(Optional.empty());

        var result = handler.execute(new Confirm("nope"));

        assertThat(result).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, IamException>) result).error())
                .isInstanceOf(IamException.InvalidToken.class);
    }
}
