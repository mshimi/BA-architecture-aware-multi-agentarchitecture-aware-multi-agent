package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.SignupSource;
import com.example.demo.iam.Role;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserState;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link User}. Package-private — used only by
 * {@link UserRepositoryAdapter}; the rest of the module talks to the {@code UserRepository} port.
 *
 * <p>The derived queries address the embedded {@code Email} / {@code Credential} value objects by their
 * components (the {@code email}, {@code signup_source} and {@code provider_user_id} columns).
 */
interface UserJpaRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail_Value(String value);

    boolean existsByEmail_Value(String value);

    @org.springframework.data.jpa.repository.Query("select u from User u join u.credentialItems c "
            + "where c.credential.source = :source and c.credential.providerUserId = :providerUserId")
    Optional<User> findByProviderIdentity(SignupSource source, String providerUserId);

    List<User> findByRoleAndStateNot(Role role, UserState state);
}