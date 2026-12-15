package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AdminAccountUseCase.Invite;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link AdminAccountUseCase}: an invitation creates a live ADMIN account with no usable
 * password and, in the same act, requests the reset that carries the "set your password" link — both announced
 * as events for the admin and email modules; an address that already has an account is refused, whatever its role.
 */
@ApplicationModuleTest
@Transactional
class AdminAccountIntegrationTest {

    @Autowired
    AdminAccountUseCase adminAccounts;

    @Autowired
    UserRepository users;

    @Test
    void anInvitationCreatesAnAdminWithoutAPasswordAndRequestsTheResetThatSetsOne(AssertablePublishedEvents events) {
        Result<UUID, IamException> result = adminAccounts.execute(
                new Invite(new Email("grace@example.com"), new UserName("Grace", "Hopper")));

        assertThat(result.isSuccess()).isTrue();
        UUID userId = ((Result.Success<UUID, IamException>) result).value();
        User user = users.findById(userId).orElseThrow();
        assertThat(user.role()).isEqualTo(Role.ADMIN);
        assertThat(user.canAuthenticate()).isTrue();
        assertThat(user.passwordCredential().orElseThrow().passwordHash()).isNull();

        assertThat(events).contains(IamEvent.UserRegistered.class)
                .matching(e -> e.userId().equals(userId) && e.role() == Role.ADMIN && !e.requiresVerification());
        assertThat(events).contains(IamEvent.UserPasswordResetRequested.class)
                .matching(e -> e.userId().equals(userId) && e.email().value().equals("grace@example.com"));
    }

    @Test
    void anAddressThatAlreadyHasAnAccountIsRefused() {
        users.save(User.registerWithEmail(
                com.example.demo.iam.internal.domain.user.Email.of(new Email("taken@example.com")),
                com.example.demo.iam.internal.domain.user.UserName.of(new UserName("Ada", "Lovelace")), "hash"));

        Result<UUID, IamException> result = adminAccounts.execute(
                new Invite(new Email("taken@example.com"), new UserName("Someone", "Else")));

        assertThat(result.isFailure()).isTrue();
        assertThat(((Result.Failure<UUID, IamException>) result).error())
                .isInstanceOf(IamException.EmailAlreadyRegistered.class);
        // and the existing account is untouched — still a customer
        assertThat(users.findByEmail("taken@example.com").orElseThrow().role()).isEqualTo(Role.CUSTOMER);
    }
}
