package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticateUserUseCase.WithEmail;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the {@code iam} authentication flow, bootstrapped standalone against H2. They
 * drive the real {@link AuthenticateUserUseCase} — handler, {@code PasswordEncoder}, JPA persistence —
 * and assert the {@code User} aggregate round-trips, the {@code UserRegistered} event is published, and
 * the lifecycle gate (email must be verified before login) holds end-to-end.
 */
@ApplicationModuleTest
@Transactional
class AuthenticateUserIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    UserRepository users;

    @Test
    void registersAnEmailAccountPersistingItAndPublishingUserRegistered(AssertablePublishedEvents events) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email("ada@example.com"), new UserPassword("Password1")));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(authed.newlyRegistered()).isTrue();
        assertThat(users.findByEmail("ada@example.com")).isPresent();
        assertThat(events).contains(IamEvent.UserRegistered.class)
                .matching(event -> event.userId().equals(authed.userId()));
    }

    /**
     * The account exists but has not proved it owns the address, so it must not be handed session material.
     * Otherwise the verification gate would only guard later logins: register with someone else's address and
     * you would be them immediately — while a login a second later is refused as inactive.
     */
    @Test
    void aFreshEmailRegistrationIsNotClearedToHoldASession() {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Grace", "Hopper"), new Email("grace@example.com"), new UserPassword("Password1")));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(authed.canAuthenticate())
                .as("a PENDING_VERIFICATION account must not be given a token by any channel")
                .isFalse();
    }

    @Test
    void rejectsDuplicateRegistration() {
        RegisterWithEmail command = new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email("dup@example.com"), new UserPassword("Password1"));
        authenticate.execute(command);

        Result<AuthenticatedUser, IamException> second = authenticate.execute(command);

        assertThat(second).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<AuthenticatedUser, IamException>) second).error())
                .isInstanceOf(IamException.EmailAlreadyRegistered.class);
    }

    @Test
    void rejectsLoginBeforeTheEmailIsVerified() {
        authenticate.execute(new RegisterWithEmail(
                UserName.of("Grace", null), new Email("grace@example.com"), new UserPassword("Password1")));

        Result<AuthenticatedUser, IamException> login = authenticate.execute(
                new WithEmail(new Email("grace@example.com"), new UserPassword("Password1")));

        assertThat(login).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<AuthenticatedUser, IamException>) login).error())
                .as("a right password on an unverified account names the real problem, not a generic inactive")
                .isInstanceOf(IamException.EmailNotVerified.class);
    }
}