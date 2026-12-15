package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.PasswordManagerUseCase.Confirm;
import com.example.demo.iam.PasswordManagerUseCase.Request;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link PasswordManagerUseCase} on H2: requesting a reset for a known email account
 * publishes {@code UserPasswordResetRequested} with a ~1h token; confirming a valid token replaces the
 * stored password hash (publishing {@code UserPasswordChanged}); an invalid token is rejected.
 */
@ApplicationModuleTest
@Transactional
class PasswordResetIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    PasswordManagerUseCase passwordManager;

    @Autowired
    TokenRepository tokens;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void requestPublishesAResetWithAShortLivedTokenForAKnownAccount(AssertablePublishedEvents events) {
        register("forgot@example.com");

        Result<Void, IamException> result = passwordManager.execute(new Request(new Email("forgot@example.com")));

        assertThat(result.isSuccess()).isTrue();
        assertThat(events).contains(IamEvent.UserPasswordResetRequested.class)
                .matching(e -> e.email().value().equals("forgot@example.com"))
                .matching(e -> e.expiresAt().isAfter(Instant.now())
                        && e.expiresAt().isBefore(Instant.now().plus(Duration.ofHours(2)))); // ~1h, not the 24h verification TTL
    }

    @Test
    void requestForAnUnknownEmailIsASilentNoOp() {
        Result<Void, IamException> result = passwordManager.execute(new Request(new Email("ghost@example.com")));

        assertThat(result.isSuccess()).isTrue(); // no leak about whether the address exists
    }

    @Test
    void confirmingTheTokenReplacesTheStoredPassword(AssertablePublishedEvents events) {
        UUID userId = register("reset@example.com"); // registered with "Password1"

        Token.Issued issued = Token.issue(userId, TokenType.PASSWORD_RESET, Duration.ofHours(1), java.time.Instant.now());
        tokens.save(issued.token());

        Result<Void, IamException> confirm =
                passwordManager.execute(new Confirm(issued.rawValue(), new UserPassword("Newpass1")));

        assertThat(confirm.isSuccess()).isTrue();
        assertThat(events).contains(IamEvent.UserPasswordChanged.class).matching(e -> e.userId().equals(userId));

        User user = users.findById(userId).orElseThrow();
        assertThat(passwordEncoder.matches("Newpass1", user.passwordCredential().orElseThrow().passwordHash())).isTrue();
        assertThat(passwordEncoder.matches("Password1", user.passwordCredential().orElseThrow().passwordHash())).isFalse();
    }

    @Test
    void theResetPagePreCheckReadsTheTokenWithoutSpendingIt() {
        UUID userId = register("precheck@example.com");
        Token.Issued issued = Token.issue(userId, TokenType.PASSWORD_RESET, Duration.ofHours(1), Instant.now());
        tokens.save(issued.token());

        // Usable before — and still usable after being asked (a read, not a consumption)...
        assertThat(passwordManager.resetTokenUsable(issued.rawValue())).isTrue();
        assertThat(passwordManager.resetTokenUsable(issued.rawValue())).isTrue();

        // ...so the same link still completes the actual reset. After that, it reads dead: once means once.
        Result<Void, IamException> confirm =
                passwordManager.execute(new Confirm(issued.rawValue(), new UserPassword("Newpass1")));
        assertThat(confirm.isSuccess()).isTrue();
        assertThat(passwordManager.resetTokenUsable(issued.rawValue())).isFalse();
        assertThat(passwordManager.resetTokenUsable("not-a-real-token")).isFalse();
    }

    @Test
    void confirmingAnInvalidTokenIsRejected() {
        Result<Void, IamException> confirm =
                passwordManager.execute(new Confirm("not-a-real-token", new UserPassword("Newpass1")));

        assertThat(confirm).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, IamException>) confirm).error())
                .isInstanceOf(IamException.InvalidToken.class);
    }

    private UUID register(String email) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword("Password1")));
        return result.getSuccess().orElseThrow().userId();
    }
}