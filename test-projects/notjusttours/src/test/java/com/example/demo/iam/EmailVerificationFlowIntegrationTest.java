package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

/**
 * Verifies the verification-token flow end-to-end through the event machinery: registering an email
 * account triggers (after commit) the {@code EmailVerificationTokenIssuer} listener, which issues a
 * token and publishes {@link IamEvent.UserAccountVerificationRequested} carrying the raw secret.
 *
 * <p>Not {@code @Transactional} — the listener runs after the registration transaction commits.
 */
@ApplicationModuleTest
class EmailVerificationFlowIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Test
    void emailSignupIssuesAndPublishesAVerificationRequest(Scenario scenario) {
        scenario.stimulate(() -> authenticate.execute(new RegisterWithEmail(
                        UserName.of("Ada", "Lovelace"),
                        new Email("verify-flow@example.com"),
                        new UserPassword("Password1"))))
                .andWaitForEventOfType(IamEvent.UserAccountVerificationRequested.class)
                .matching(event -> event.email().value().equals("verify-flow@example.com"))
                .toArriveAndVerify(event -> {
                    assertThat(event.rawToken()).isNotBlank();
                    assertThat(event.expiresAt()).isAfter(Instant.now());
                });
    }
}