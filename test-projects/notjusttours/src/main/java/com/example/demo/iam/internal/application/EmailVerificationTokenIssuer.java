package com.example.demo.iam.internal.application;

import com.example.demo.iam.IamEvent;
import com.example.demo.iam.VerifyEmailUseCase;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Issues an email-verification token whenever an account that needs confirmation is registered. Listens
 * to iam's own {@link IamEvent.UserRegistered}; OAuth signups ({@code requiresVerification == false}) are
 * skipped — the provider already vouched for the email.
 *
 * <p>Runs after the registration transaction commits (via {@code @ApplicationModuleListener}) and
 * delegates to {@link VerifyEmailUseCase} with the original account ID and email. A delayed event
 * cannot issue a token for a replacement account that later registered with the same email.
 */
@Component
class EmailVerificationTokenIssuer {

    private final VerifyEmailUseCase verifyEmail;

    EmailVerificationTokenIssuer(VerifyEmailUseCase verifyEmail) {
        this.verifyEmail = verifyEmail;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserRegistered event) {
        if (event.requiresVerification()) {
            verifyEmail.execute(new VerifyEmailUseCase.IssueForRegistration(
                    event.userId(), event.email()));
        }
    }
}
