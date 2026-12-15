package com.example.demo.customer.internal.domain.profile;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link CustomerProfile} aggregate, keyed by the {@code iam} user id. An
 * adapter under {@code internal/infrastructure} will implement it over Spring Data JPA once the write/read
 * sides are built.
 */
public interface CustomerProfileRepository {

    CustomerProfile save(CustomerProfile profile);

    Optional<CustomerProfile> findById(UUID userId);
}
