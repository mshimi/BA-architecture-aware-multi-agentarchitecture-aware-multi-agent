package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticateUserUseCase.WithEmail;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link VerifyEmailUseCase} on H2: confirming a valid token activates a pending
 * account (publishing {@code UserEmailVerified}) so login then succeeds; an invalid token is rejected.
 */
@ApplicationModuleTest
@Transactional
class VerifyEmailIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    VerifyEmailUseCase verifyEmail;

    @Autowired
    TokenRepository tokens;

    @Test
    void confirmingTheTokenActivatesTheAccountSoLoginSucceeds(AssertablePublishedEvents events) {
        UUID userId = register("verify@example.com");
        // Before verification, login is blocked.
        assertThat(login("verify@example.com").isFailure()).isTrue();

        Token.Issued issued = Token.issue(userId, TokenType.EMAIL_VERIFICATION, Duration.ofHours(1), java.time.Instant.now());
        tokens.save(issued.token());

        Result<Void, IamException> confirm = verifyEmail.execute(new VerifyEmailUseCase.Confirm(issued.rawValue()));

        assertThat(confirm.isSuccess()).isTrue();
        assertThat(events).contains(IamEvent.UserEmailVerified.class).matching(e -> e.userId().equals(userId));
        assertThat(login("verify@example.com").isSuccess()).isTrue(); // now active
    }

    @Test
    void confirmingAnInvalidTokenIsRejected() {
        Result<Void, IamException> confirm = verifyEmail.execute(new VerifyEmailUseCase.Confirm("not-a-real-token"));

        assertThat(confirm).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, IamException>) confirm).error())
                .isInstanceOf(IamException.InvalidToken.class);
    }

    private UUID register(String email) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword("Password1")));
        return result.getSuccess().orElseThrow().userId();
    }

    private Result<AuthenticatedUser, IamException> login(String email) {
        return authenticate.execute(new WithEmail(new Email(email), new UserPassword("Password1")));
    }
}