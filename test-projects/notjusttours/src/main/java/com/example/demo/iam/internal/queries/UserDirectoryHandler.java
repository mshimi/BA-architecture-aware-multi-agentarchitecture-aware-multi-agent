package com.example.demo.iam.internal.queries;

import com.example.demo.iam.UserDirectory;
import com.example.demo.iam.Role;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.annotations.Queries;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Implements {@link UserDirectory} over the user aggregate — a plain read, no state touched. */
@Queries
@Transactional(readOnly = true)
class UserDirectoryHandler implements UserDirectory {

    private final UserRepository users;

    UserDirectoryHandler(UserRepository users) {
        this.users = users;
    }

    @Override
    public Optional<UserContact> findContact(UUID userId) {
        return users.findById(userId).map(UserDirectoryHandler::toContact);
    }

    @Override
    public List<UserContact> findContactsByRole(Role role) {
        return users.findByRole(role).stream().map(UserDirectoryHandler::toContact).toList();
    }

    private static UserContact toContact(User user) {
        return new UserContact(user.id(), user.email().value(), user.name().displayName());
    }
}
