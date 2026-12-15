package com.example.demo.iam.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.iam.IamException;
import com.example.demo.iam.PasswordManagerUseCase.Change;
import com.example.demo.iam.PasswordManagerUseCase.Confirm;
import com.example.demo.iam.PasswordManagerUseCase.Request;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.token.UserTokens;
import com.example.demo.iam.internal.domain.token.UserTokensRepository;
import com.example.demo.iam.internal.domain.user.Credential;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Unit tests for {@link PasswordManagerHandler}: mocked repositories + a real {@link BCryptPasswordEncoder}
 * (so hashing / matching is exercised for real) over the three flows — {@code Request} (issue + publish,
 * silent no-op otherwise), {@code Confirm} (consume reset token, set password) and {@code Change} (verify
 * current password, set new one).
 */
class PasswordManagerHandlerTest {

    private UserRepository users;
    private UserTokensRepository userTokens;
    private TokenRepository tokens;
    private PasswordEncoder passwordEncoder;
    private ApplicationEventPublisher events;
    private PasswordManagerHandler handler;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        userTokens = mock(UserTokensRepository.class);
        tokens = mock(TokenRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        events = mock(ApplicationEventPublisher.class);
        handler = new PasswordManagerHandler(users, userTokens, tokens, passwordEncoder, events, Clock.systemUTC());
    }

    // --- Request -----------------------------------------------------------------------------------

    @Test
    void requestIssuesAndPublishesForAnEmailAccount() {
        UUID userId = UUID.randomUUID();
        User user = mock(User.class);
        when(user.id()).thenReturn(userId);
        when(user.hasPassword()).thenReturn(true);
        when(user.passwordCredential()).thenReturn(java.util.Optional.of(Credential.emailPassword("hash")));
        when(users.findByEmail("ada@example.com")).thenReturn(Optional.of(user));
        UserTokens held = UserTokens.reconstitute(userId, TokenType.PASSWORD_RESET, List.of());
        when(userTokens.load(eq(userId), eq(TokenType.PASSWORD_RESET), any())).thenReturn(held);

        Result<Void, IamException> result = handler.execute(new Request(new Email("ada@example.com")));

        assertThat(result.isSuccess()).isTrue();
        verify(userTokens).save(held);
        verify(events).publishEvent(any(IamEvent.UserPasswordResetRequested.class));
    }

    @Test
    void requestIsASilentNoOpForAnUnknownEmail() {
        when(users.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        Result<Void, IamException> result = handler.execute(new Request(new Email("ghost@example.com")));

        assertThat(result.isSuccess()).isTrue();
        verify(userTokens, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void requestIsASilentNoOpForAnOAuthAccount() {
        User user = mock(User.class);
        when(user.hasPassword()).thenReturn(false);
        when(users.findByEmail("ada@example.com")).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new Request(new Email("ada@example.com")));

        assertThat(result.isSuccess()).isTrue();
        verify(userTokens, never()).save(any());
        verifyNoInteractions(events);
    }

    // --- Confirm -----------------------------------------------------------------------------------

    @Test
    void confirmConsumesTheTokenAndSetsTheNewPassword() {
        UUID userId = UUID.randomUUID();
        Token.Issued issued = Token.issue(userId, TokenType.PASSWORD_RESET, Duration.ofHours(1), java.time.Instant.now());
        when(tokens.findByRawToken(issued.rawValue(), TokenType.PASSWORD_RESET)).thenReturn(Optional.of(issued.token()));
        User user = mock(User.class);
        when(users.findById(userId)).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new Confirm(issued.rawValue(), new UserPassword("Newpass1")));

        assertThat(result.isSuccess()).isTrue();
        verify(tokens).save(issued.token());
        ArgumentCaptor<String> newHash = ArgumentCaptor.forClass(String.class);
        verify(user).changePassword(newHash.capture(), org.mockito.ArgumentMatchers.any());
        assertThat(passwordEncoder.matches("Newpass1", newHash.getValue())).isTrue();
        verify(users).save(user);
    }

    @Test
    void confirmRejectsAnUnknownToken() {
        when(tokens.findByRawToken("not-a-real-token", TokenType.PASSWORD_RESET)).thenReturn(Optional.empty());

        Result<Void, IamException> result = handler.execute(new Confirm("not-a-real-token", new UserPassword("Newpass1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.InvalidToken.class);
        verify(users, never()).save(any());
    }

    @Test
    void confirmRejectsAnAlreadyUsedToken() {
        UUID userId = UUID.randomUUID();
        Token.Issued issued = Token.issue(userId, TokenType.PASSWORD_RESET, Duration.ofHours(1), java.time.Instant.now());
        issued.token().consume(issued.rawValue(), Instant.now()); // already used once
        when(tokens.findByRawToken(issued.rawValue(), TokenType.PASSWORD_RESET)).thenReturn(Optional.of(issued.token()));

        Result<Void, IamException> result = handler.execute(new Confirm(issued.rawValue(), new UserPassword("Newpass1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.InvalidToken.class);
        verify(users, never()).save(any());
    }

    // --- The reset page's pre-check ----------------------------------------------------------------

    @Test
    void aLiveResetTokenReadsAsUsableWithoutBeingConsumed() {
        UUID userId = UUID.randomUUID();
        Token.Issued issued = Token.issue(userId, TokenType.PASSWORD_RESET, Duration.ofHours(1), Instant.now());
        when(tokens.findByRawToken(issued.rawValue(), TokenType.PASSWORD_RESET))
                .thenReturn(Optional.of(issued.token()));

        assertThat(handler.resetTokenUsable(issued.rawValue())).isTrue();
        // A read, not a consumption: the same link must still complete the actual reset afterwards.
        verify(tokens, never()).save(any());
        assertThat(issued.token().usableAt(Instant.now())).isTrue();
    }

    @Test
    void aUsedResetTokenReadsAsDead() {
        UUID userId = UUID.randomUUID();
        Token.Issued issued = Token.issue(userId, TokenType.PASSWORD_RESET, Duration.ofHours(1), Instant.now());
        issued.token().consume(issued.rawValue(), Instant.now());   // reset links work exactly once
        when(tokens.findByRawToken(issued.rawValue(), TokenType.PASSWORD_RESET))
                .thenReturn(Optional.of(issued.token()));

        assertThat(handler.resetTokenUsable(issued.rawValue())).isFalse();
    }

    @Test
    void anExpiredResetTokenReadsAsDead() {
        UUID userId = UUID.randomUUID();
        Token.Issued issued = Token.issue(userId, TokenType.PASSWORD_RESET, Duration.ofHours(1),
                Instant.now().minus(Duration.ofHours(2)));   // issued two hours ago, one-hour life
        when(tokens.findByRawToken(issued.rawValue(), TokenType.PASSWORD_RESET))
                .thenReturn(Optional.of(issued.token()));

        assertThat(handler.resetTokenUsable(issued.rawValue())).isFalse();
    }

    @Test
    void anUnknownOrBlankTokenReadsAsDead() {
        when(tokens.findByRawToken("not-a-real-token", TokenType.PASSWORD_RESET)).thenReturn(Optional.empty());

        assertThat(handler.resetTokenUsable("not-a-real-token")).isFalse();
        assertThat(handler.resetTokenUsable("")).isFalse();
        assertThat(handler.resetTokenUsable(null)).isFalse();
    }

    // --- Change ------------------------------------------------------------------------------------

    @Test
    void changeSetsTheNewPasswordWhenTheCurrentOneMatches() {
        UUID userId = UUID.randomUUID();
        User user = mock(User.class);
        when(user.hasPassword()).thenReturn(true);
        when(user.passwordCredential()).thenReturn(java.util.Optional.of(Credential.emailPassword(passwordEncoder.encode("Password1"))));
        when(users.findById(userId)).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(
                new Change(userId, new UserPassword("Password1"), new UserPassword("Newpass1")));

        assertThat(result.isSuccess()).isTrue();
        ArgumentCaptor<String> newHash = ArgumentCaptor.forClass(String.class);
        verify(user).changePassword(newHash.capture(), org.mockito.ArgumentMatchers.any());
        assertThat(passwordEncoder.matches("Newpass1", newHash.getValue())).isTrue();
        verify(users).save(user);
    }

    @Test
    void changeRejectsAnOAuthAccount() {
        UUID userId = UUID.randomUUID();
        User user = mock(User.class);
        when(user.hasPassword()).thenReturn(false);
        when(users.findById(userId)).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(
                new Change(userId, new UserPassword("Password1"), new UserPassword("Newpass1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.NotAPasswordAccount.class);
        verify(user, never()).changePassword(any(), any());
        verify(users, never()).save(any());
    }

    @Test
    void changeRejectsAWrongCurrentPassword() {
        UUID userId = UUID.randomUUID();
        User user = mock(User.class);
        when(user.hasPassword()).thenReturn(true);
        when(user.passwordCredential()).thenReturn(java.util.Optional.of(Credential.emailPassword(passwordEncoder.encode("Password1"))));
        when(users.findById(userId)).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(
                new Change(userId, new UserPassword("Wrongpass1"), new UserPassword("Newpass1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.InvalidCredentials.class);
        verify(user, never()).changePassword(any(), any());
        verify(users, never()).save(any());
    }

    @Test
    void changeRejectsAnUnknownUser() {
        UUID userId = UUID.randomUUID();
        when(users.findById(userId)).thenReturn(Optional.empty());

        Result<Void, IamException> result = handler.execute(
                new Change(userId, new UserPassword("Password1"), new UserPassword("Newpass1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.UserNotFound.class);
    }

    private static IamException errorOf(Result<Void, IamException> result) {
        assertThat(result.isFailure()).isTrue();
        return ((Result.Failure<Void, IamException>) result).error();
    }
}