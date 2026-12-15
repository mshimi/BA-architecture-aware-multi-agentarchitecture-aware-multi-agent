package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.SignupSource;
import com.example.demo.iam.Role;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserState;
import com.example.demo.iam.internal.domain.user.UserRepository;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link UserRepository} over the Spring Data
 * {@link UserJpaRepository}. The only place the JPA repository is used.
 */
@Repository
class UserRepositoryAdapter implements UserRepository {

    private final UserJpaRepository jpa;

    UserRepositoryAdapter(UserJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public User save(User user) {
        return jpa.save(user);
    }

    @Override
    public Optional<User> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return jpa.findByEmail_Value(email);
    }

    @Override
    public boolean existsByEmail(String email) {
        return jpa.existsByEmail_Value(email);
    }

    @Override
    public List<User> findByRole(Role role) {
        return jpa.findByRoleAndStateNot(role, UserState.DELETED);
    }

    @Override
    public Optional<User> findByProviderUserId(SignupSource source, String providerUserId) {
        return jpa.findByProviderIdentity(source, providerUserId);
    }
}