package com.example.demo.iam.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticateUserUseCase.WithEmail;
import com.example.demo.iam.AuthenticateUserUseCase.WithGoogle;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.IamException;
import com.example.demo.iam.Role;
import com.example.demo.iam.internal.application.OAuthIdentityClient.OAuthIdentity;
import com.example.demo.iam.internal.domain.user.Credential;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Unit tests for {@link AuthenticateUserHandler}: a mocked {@link UserRepository} plus a real
 * {@link BCryptPasswordEncoder} (so hashing / matching is exercised for real). Login stubs the stored
 * {@code User} as a mock to set its lifecycle state, which has no setter on the aggregate.
 */
class AuthenticateUserHandlerTest {

    private UserRepository users;
    private PasswordEncoder passwordEncoder;
    private OAuthIdentityClient oauthClient;
    private AuthenticateUserHandler handler;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        oauthClient = mock(OAuthIdentityClient.class);
        handler = new AuthenticateUserHandler(users, passwordEncoder, oauthClient,
                java.time.Clock.fixed(java.time.Instant.parse("2026-08-10T12:00:00Z"), java.time.ZoneOffset.UTC));
    }

    @Test
    void registersANewEmailAccountAsAPendingCustomerAndHashesThePassword() {
        when(users.existsByEmail("ada@example.com")).thenReturn(false);

        Result<AuthenticatedUser, IamException> result = handler.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email("Ada@Example.com"), new UserPassword("Password1")));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(authed.newlyRegistered()).isTrue();
        assertThat(authed.email().value()).isEqualTo("ada@example.com");
        assertThat(authed.displayName()).isEqualTo("Ada Lovelace");
        assertThat(authed.role()).isEqualTo(Role.CUSTOMER);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        User user = saved.getValue();
        assertThat(user.email().value()).isEqualTo("ada@example.com");
        assertThat(user.canAuthenticate()).isFalse(); // email signup starts PENDING_VERIFICATION
        assertThat(user.passwordCredential().orElseThrow().passwordHash()).isNotEqualTo("Password1");
        assertThat(passwordEncoder.matches("Password1", user.passwordCredential().orElseThrow().passwordHash())).isTrue();
    }

    @Test
    void rejectsRegistrationWhenTheEmailAlreadyExists() {
        when(users.existsByEmail("ada@example.com")).thenReturn(true);

        Result<AuthenticatedUser, IamException> result = handler.execute(new RegisterWithEmail(
                UserName.of("Ada", null), new Email("ada@example.com"), new UserPassword("Password1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.EmailAlreadyRegistered.class);
        verify(users, never()).save(any());
    }

    @Test
    void logsInAnActiveEmailUserWithTheCorrectPassword() {
        User user = activeEmailUser("grace@example.com", "Password1");
        when(users.findByEmail("grace@example.com")).thenReturn(Optional.of(user));

        Result<AuthenticatedUser, IamException> result = handler.execute(
                new WithEmail(new Email("grace@example.com"), new UserPassword("Password1")));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(authed.newlyRegistered()).isFalse();
        assertThat(authed.email().value()).isEqualTo("grace@example.com");
    }

    @Test
    void rejectsLoginWithAWrongPassword() {
        User user = activeEmailUser("grace@example.com", "Password1");
        when(users.findByEmail("grace@example.com")).thenReturn(Optional.of(user));

        Result<AuthenticatedUser, IamException> result = handler.execute(
                new WithEmail(new Email("grace@example.com"), new UserPassword("Wrongpass1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.InvalidCredentials.class);
    }

    @Test
    void rejectsLoginForAnUnknownEmail() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        Result<AuthenticatedUser, IamException> result = handler.execute(
                new WithEmail(new Email("nobody@example.com"), new UserPassword("Password1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.InvalidCredentials.class);
    }

    @Test
    void rejectsLoginWhenTheAccountIsNotYetVerified() {
        User pending = mock(User.class);
        when(pending.passwordCredential()).thenReturn(java.util.Optional.of(Credential.emailPassword(passwordEncoder.encode("Password1"))));
        when(pending.canAuthenticate()).thenReturn(false);
        when(pending.isPendingVerification()).thenReturn(true);
        when(users.findByEmail("ada@example.com")).thenReturn(Optional.of(pending));

        Result<AuthenticatedUser, IamException> result = handler.execute(
                new WithEmail(new Email("ada@example.com"), new UserPassword("Password1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.EmailNotVerified.class);
    }

    @Test
    void rejectsLoginWhenTheAccountIsDeactivated() {
        User deactivated = mock(User.class);
        when(deactivated.passwordCredential()).thenReturn(java.util.Optional.of(Credential.emailPassword(passwordEncoder.encode("Password1"))));
        when(deactivated.canAuthenticate()).thenReturn(false);
        when(deactivated.isPendingVerification()).thenReturn(false);
        when(users.findByEmail("ada@example.com")).thenReturn(Optional.of(deactivated));

        Result<AuthenticatedUser, IamException> result = handler.execute(
                new WithEmail(new Email("ada@example.com"), new UserPassword("Password1")));

        assertThat(errorOf(result)).isInstanceOf(IamException.AccountInactive.class);
    }

    @Test
    void registersANewActiveCustomerOnFirstOAuthSignIn() {
        when(oauthClient.exchange(SignupSource.GOOGLE, "auth-code"))
                .thenReturn(new OAuthIdentity("google-sub-123", "Ada@Example.com", "Ada Lovelace"));
        when(users.findByProviderUserId(SignupSource.GOOGLE, "google-sub-123")).thenReturn(Optional.empty());
        when(users.existsByEmail("ada@example.com")).thenReturn(false);

        Result<AuthenticatedUser, IamException> result = handler.execute(new WithGoogle("auth-code"));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(authed.newlyRegistered()).isTrue();
        assertThat(authed.email().value()).isEqualTo("ada@example.com");
        assertThat(authed.displayName()).isEqualTo("Ada Lovelace");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        User user = saved.getValue();
        assertThat(user.canAuthenticate()).isTrue(); // OAuth signups start ACTIVE — the provider vouches for the email
        assertThat(user.signupSource()).isEqualTo(SignupSource.GOOGLE);
        assertThat(user.credentials().all().getFirst().credential().providerUserId()).isEqualTo("google-sub-123");
    }

    @Test
    void logsInAReturningOAuthUserByProviderSubject() {
        User existing = mock(User.class);
        when(existing.id()).thenReturn(UUID.randomUUID());
        when(existing.email()).thenReturn(new com.example.demo.iam.internal.domain.user.Email("ada@example.com"));
        when(existing.name()).thenReturn(new com.example.demo.iam.internal.domain.user.UserName("Ada", "Lovelace"));
        when(existing.role()).thenReturn(Role.CUSTOMER);
        when(existing.canAuthenticate()).thenReturn(true);
        when(oauthClient.exchange(SignupSource.GOOGLE, "auth-code"))
                .thenReturn(new OAuthIdentity("google-sub-123", "ada@example.com", "Ada Lovelace"));
        when(users.findByProviderUserId(SignupSource.GOOGLE, "google-sub-123")).thenReturn(Optional.of(existing));

        Result<AuthenticatedUser, IamException> result = handler.execute(new WithGoogle("auth-code"));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(authed.newlyRegistered()).isFalse();
        verify(users, never()).save(any());
    }

    @Test
    void rejectsOAuthSignInWhenTheEmailBelongsToAnotherAccount() {
        when(oauthClient.exchange(SignupSource.GOOGLE, "auth-code"))
                .thenReturn(new OAuthIdentity("google-sub-123", "taken@example.com", "Taken User"));
        when(users.findByProviderUserId(SignupSource.GOOGLE, "google-sub-123")).thenReturn(Optional.empty());
        when(users.existsByEmail("taken@example.com")).thenReturn(true);

        Result<AuthenticatedUser, IamException> result = handler.execute(new WithGoogle("auth-code"));

        assertThat(errorOf(result)).isInstanceOf(IamException.EmailAlreadyRegistered.class);
        verify(users, never()).save(any());
    }

    @Test
    void mapsAFailedProviderExchangeToIdentityProviderError() {
        when(oauthClient.exchange(SignupSource.GOOGLE, "bad-code"))
                .thenThrow(new RuntimeException("token endpoint rejected the code"));

        Result<AuthenticatedUser, IamException> result = handler.execute(new WithGoogle("bad-code"));

        assertThat(errorOf(result)).isInstanceOf(IamException.IdentityProviderError.class);
        verify(users, never()).save(any());
    }

    // ── failed-login lockout ─────────────────────────────────────────────────────────────────────

    /** A real ACTIVE aggregate, because the lockout counter lives on it and a mock would not count. */
    private User realActiveEmailUser(String email, String rawPassword) {
        User user = User.registerWithEmail(
                com.example.demo.iam.internal.domain.user.Email.of(new Email(email)),
                com.example.demo.iam.internal.domain.user.UserName.of(UserName.of("Grace", "Hopper")),
                passwordEncoder.encode(rawPassword));
        user.verifyEmail();
        return user;
    }

    @Test
    void theFifthWrongPasswordLocksTheAccountEvenAgainstTheRightOne() {
        User user = realActiveEmailUser("grace@example.com", "Password1");
        when(users.findByEmail("grace@example.com")).thenReturn(Optional.of(user));

        for (int attempt = 0; attempt < 5; attempt++) {
            Result<AuthenticatedUser, IamException> wrong = handler.execute(
                    new WithEmail(new Email("grace@example.com"), new UserPassword("Wrongpass1")));
            assertThat(errorOf(wrong)).isInstanceOf(IamException.InvalidCredentials.class);
        }

        // The right password now bounces too — a lock that only stopped wrong guesses would be a
        // password oracle, and the counter is persisted on every failure.
        Result<AuthenticatedUser, IamException> right = handler.execute(
                new WithEmail(new Email("grace@example.com"), new UserPassword("Password1")));
        assertThat(errorOf(right)).isInstanceOf(IamException.AccountLocked.class);
        verify(users, org.mockito.Mockito.times(5)).save(user);
    }

    @Test
    void aSuccessfulLoginResetsTheCounter() {
        User user = realActiveEmailUser("grace@example.com", "Password1");
        when(users.findByEmail("grace@example.com")).thenReturn(Optional.of(user));

        for (int attempt = 0; attempt < 4; attempt++) {
            handler.execute(new WithEmail(new Email("grace@example.com"), new UserPassword("Wrongpass1")));
        }
        assertThat(handler.execute(new WithEmail(new Email("grace@example.com"), new UserPassword("Password1")))
                .isSuccess()).isTrue();

        // The slate is clean: the next wrong guess is the FIRST of a new window, not the locking fifth.
        Result<AuthenticatedUser, IamException> wrong = handler.execute(
                new WithEmail(new Email("grace@example.com"), new UserPassword("Wrongpass1")));
        assertThat(errorOf(wrong)).isInstanceOf(IamException.InvalidCredentials.class);
    }

    @Test
    void anExpiredLockGrantsAFreshWindowInsteadOfAnInstantRelock() {
        java.time.Instant t0 = java.time.Instant.parse("2026-08-10T12:00:00Z");
        User user = realActiveEmailUser("grace@example.com", "Password1");

        for (int attempt = 0; attempt < 5; attempt++) {
            user.recordFailedLogin(t0);
        }
        assertThat(user.isLockedAt(t0.plus(java.time.Duration.ofMinutes(14)))).isTrue();
        assertThat(user.isLockedAt(t0.plus(java.time.Duration.ofMinutes(16)))).isFalse();

        // One more failure after the lock lifted starts a fresh count of five.
        user.recordFailedLogin(t0.plus(java.time.Duration.ofMinutes(16)));
        assertThat(user.isLockedAt(t0.plus(java.time.Duration.ofMinutes(17)))).isFalse();
    }

    private User activeEmailUser(String email, String rawPassword) {
        User user = mock(User.class);
        when(user.id()).thenReturn(UUID.randomUUID());
        when(user.email()).thenReturn(new com.example.demo.iam.internal.domain.user.Email(email));
        when(user.name()).thenReturn(new com.example.demo.iam.internal.domain.user.UserName("Grace", "Hopper"));
        when(user.role()).thenReturn(Role.CUSTOMER);
        when(user.canAuthenticate()).thenReturn(true);
        when(user.passwordCredential()).thenReturn(java.util.Optional.of(Credential.emailPassword(passwordEncoder.encode(rawPassword))));
        return user;
    }

    private static IamException errorOf(Result<AuthenticatedUser, IamException> result) {
        assertThat(result.isFailure()).isTrue();
        return ((Result.Failure<AuthenticatedUser, IamException>) result).error();
    }
}