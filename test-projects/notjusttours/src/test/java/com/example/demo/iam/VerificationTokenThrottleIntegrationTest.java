package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.token.UserTokensRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration test for the verification-token issuance throttle on H2: two rapid resends only mint one
 * token, because the second is inside the 60s cooldown.
 */
@ApplicationModuleTest
@Transactional
class VerificationTokenThrottleIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    VerifyEmailUseCase verifyEmail;

    @Autowired
    UserTokensRepository userTokens;

    @Test
    void rapidResendsAreThrottledByTheCooldown() {
        UUID userId = register("throttle@example.com");

        verifyEmail.execute(new VerifyEmailUseCase.Resend(new Email("throttle@example.com")));  // mints one
        verifyEmail.execute(new VerifyEmailUseCase.Resend(new Email("throttle@example.com")));  // within cooldown → no-op

        assertThat(userTokens.load(userId, TokenType.EMAIL_VERIFICATION, Instant.now()).activeCount()).isEqualTo(1);
    }

    private UUID register(String email) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword("Password1")));
        return result.getSuccess().orElseThrow().userId();
    }
}