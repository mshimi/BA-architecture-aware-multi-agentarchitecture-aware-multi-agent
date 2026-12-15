package com.example.demo.iam.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.iam.AuthenticateUserUseCase.WithGoogle;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.IamException;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.application.OAuthIdentityClient.OAuthIdentity;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Locks in the diagnostics of a failed OAuth sign-in ({@link OutputCaptureExtension}): the API response is
 * the deliberately opaque {@code IDENTITY_PROVIDER_ERROR} (the root cause may carry provider secrets or
 * authorization codes), so the log line the handler writes is the <em>only</em> place ops can see why a
 * provider login is failing. If someone removes it, sign-in outages become undebuggable — that regression
 * is what these tests catch.
 */
@ExtendWith(OutputCaptureExtension.class)
class AuthenticateUserHandlerLoggingTest {

    private OAuthIdentityClient oauthClient;
    private AuthenticateUserHandler handler;

    @BeforeEach
    void setUp() {
        oauthClient = mock(OAuthIdentityClient.class);
        handler = new AuthenticateUserHandler(mock(UserRepository.class), mock(PasswordEncoder.class), oauthClient,
                java.time.Clock.systemUTC());
    }

    @Test
    void aFailedExchangeLogsTheRootCauseTheClientNeverSees(CapturedOutput output) {
        when(oauthClient.exchange(any(), any()))
                .thenThrow(new IllegalStateException("token endpoint answered 400: invalid_grant"));

        Result<AuthenticatedUser, IamException> result = handler.execute(new WithGoogle("bad-code"));

        assertThat(result.getSuccess()).isEmpty();
        assertThat(output).contains("OAuth code exchange with GOOGLE failed")
                .contains("token endpoint answered 400: invalid_grant");
    }

    @Test
    void anIncompleteIdentityLogsWhatWasMissing(CapturedOutput output) {
        when(oauthClient.exchange(SignupSource.GOOGLE, "auth-code"))
                .thenReturn(new OAuthIdentity("google-sub-123", null, "Ada Lovelace"));

        Result<AuthenticatedUser, IamException> result = handler.execute(new WithGoogle("auth-code"));

        assertThat(result.getSuccess()).isEmpty();
        assertThat(output).contains("OAuth exchange with GOOGLE returned an incomplete identity");
    }
}
