package com.example.demo.iam.internal.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import com.example.demo.iam.VerifyEmailUseCase;
import com.example.demo.iam.VerifyEmailUseCase.IssueForRegistration;
import com.example.demo.shared.inputs.Email;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link EmailVerificationTokenIssuer}: email signups delegate to
 * {@link VerifyEmailUseCase} as an {@link IssueForRegistration}; OAuth signups are skipped.
 */
class EmailVerificationTokenIssuerTest {

    private final VerifyEmailUseCase verifyEmail = mock(VerifyEmailUseCase.class);
    private final EmailVerificationTokenIssuer issuer = new EmailVerificationTokenIssuer(verifyEmail);

    @Test
    void issuesForEmailSignups() {
        Email email = new Email("ada@example.com");
        UUID userId = UUID.randomUUID();

        issuer.on(new IamEvent.UserRegistered(userId, email, Role.CUSTOMER, true));

        verify(verifyEmail).execute(new IssueForRegistration(userId, email));
    }

    @Test
    void skipsOAuthSignupsThatDoNotRequireVerification() {
        issuer.on(new IamEvent.UserRegistered(UUID.randomUUID(), new Email("grace@example.com"), Role.CUSTOMER, false));

        verifyNoInteractions(verifyEmail);
    }
}
