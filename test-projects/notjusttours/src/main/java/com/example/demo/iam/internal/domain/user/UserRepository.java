package com.example.demo.iam.internal.domain.user;

import com.example.demo.iam.SignupSource;
import com.example.demo.iam.Role;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link User} aggregate. Framework-agnostic — an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface UserRepository {

    User save(User user);

    /** Look up an account by its id. */
    Optional<User> findById(UUID id);

    /** Look up an account by its (normalised) email address. */
    Optional<User> findByEmail(String email);

    /** Whether an account already exists for the (normalised) email address. */
    boolean existsByEmail(String email);

    /** Look up an OAuth account by its provider and the provider's subject id (the {@code sub}). */
    Optional<User> findByProviderUserId(SignupSource source, String providerUserId);

    /** Every account holding {@code role} that is not deleted — for the small staff roles, never the customer population. */
    List<User> findByRole(Role role);
}