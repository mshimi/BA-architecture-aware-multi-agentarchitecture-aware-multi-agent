package com.example.demo.iam.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.iam.IamException;
import com.example.demo.iam.UserStateManagementUseCase.Deactivate;
import com.example.demo.iam.UserStateManagementUseCase.Delete;
import com.example.demo.iam.UserStateManagementUseCase.Reactivate;
import com.example.demo.iam.internal.domain.user.Email;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserName;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link UserStateManagementHandler}: a mocked {@link UserRepository} plus real
 * {@link User} aggregates (built via the factories), so the actual {@code UserState} transitions run.
 */
class UserStateManagementHandlerTest {

    private UserRepository users;
    private UserStateManagementHandler handler;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        handler = new UserStateManagementHandler(users, java.time.Clock.systemUTC());
    }

    @Test
    void deactivateAppliesTheTransitionAndSaves() {
        User user = activeUser();
        when(users.findById(user.id())).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new Deactivate(user.id(), "policy breach"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(user.canAuthenticate()).isFalse();
        verify(users).save(user);
    }

    @Test
    void deleteTombstonesTheEmailAndSaves() {
        User user = User.registerWithEmail(new Email("ada@example.com"), new UserName("Ada", "Lovelace"), "hash");
        when(users.findById(user.id())).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new Delete(user.id()));

        assertThat(result.isSuccess()).isTrue();
        assertThat(user.email().value()).startsWith("deleted-" + user.id() + "-");
        verify(users).save(user);
    }

    @Test
    void failsWithUserNotFoundWhenTheTargetDoesNotExist() {
        UUID missing = UUID.randomUUID();
        when(users.findById(missing)).thenReturn(Optional.empty());

        Result<Void, IamException> result = handler.execute(new Reactivate(missing));

        assertThat(result.isFailure()).isTrue();
        assertThat(((Result.Failure<Void, IamException>) result).error())
                .isInstanceOf(IamException.UserNotFound.class);
        verify(users, never()).save(any());
    }

    /** OAuth signups start ACTIVE, the only state from which {@code deactivate} is legal. */
    private static User activeUser() {
        return User.registerWithOAuth(SignupSource.GOOGLE, "sub-1", new Email("grace@example.com"),
                new UserName("Grace", "Hopper"));
    }
}