package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link UserStateManagementUseCase}, bootstrapped standalone against H2: drives
 * the real handler + JPA, asserting the transition persists, publishes its event, and (for delete) frees
 * the email for re-registration.
 */
@ApplicationModuleTest
@Transactional
class UserStateManagementIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    UserStateManagementUseCase manage;

    @Autowired
    UserRepository users;

    @Test
    void deleteSoftDeletesPublishesTheEventAndFreesTheEmail(AssertablePublishedEvents events) {
        UUID userId = register("ada@example.com");

        Result<Void, IamException> result = manage.execute(new UserStateManagementUseCase.Delete(userId));

        assertThat(result.isSuccess()).isTrue();
        assertThat(users.findByEmail("ada@example.com")).isEmpty(); // original address freed
        assertThat(events).contains(IamEvent.UserDeleted.class)
                .matching(event -> event.userId().equals(userId));
    }

    @Test
    void suspendPublishesUserSuspendedWithTheReason(AssertablePublishedEvents events) {
        UUID userId = register("spam@example.com");

        Result<Void, IamException> result =
                manage.execute(new UserStateManagementUseCase.Suspend(userId, "spamming"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(events).contains(IamEvent.UserSuspended.class)
                .matching(event -> event.userId().equals(userId) && event.reason().equals("spamming"));
    }

    @Test
    void failsWithUserNotFoundForAnUnknownUser() {
        Result<Void, IamException> result =
                manage.execute(new UserStateManagementUseCase.Reactivate(UUID.randomUUID()));

        assertThat(result).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, IamException>) result).error())
                .isInstanceOf(IamException.UserNotFound.class);
    }

    private UUID register(String email) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword("Password1")));
        return result.getSuccess().orElseThrow().userId();
    }
}