package com.example.demo.iam.internal.application;

import com.example.demo.iam.IamException;
import com.example.demo.iam.UserStateManagementUseCase;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link UserStateManagementUseCase}: loads the target user and applies the requested
 * {@code UserState} transition on the aggregate (which publishes the matching {@code IamEvent} on
 * save). The aggregate enforces transition legality — an illegal move throws, rolling back the tx.
 */
@UseCase
class UserStateManagementHandler implements UserStateManagementUseCase {

    private final UserRepository users;
    private final java.time.Clock clock;

    UserStateManagementHandler(UserRepository users, java.time.Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result<Void, IamException> execute(Command command) {
        Optional<User> found = users.findById(command.userId());
        if (found.isEmpty()) {
            return Result.failure(new IamException.UserNotFound(command.userId()));
        }
        User user = found.get();

        switch (command) {
            case Deactivate c -> user.deactivate(c.reason(), clock.instant());
            case Reactivate ignored -> user.reactivate();
            case Suspend c -> user.suspend(c.reason(), clock.instant());
            case Reinstate ignored -> user.reinstate();
            case Delete ignored -> user.delete(clock.instant());
        }

        users.save(user);
        return Result.success(null);
    }
}