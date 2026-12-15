package com.example.demo.customer.internal.infrastructure;

import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link CustomerProfileRepository} over {@link CustomerProfileJpaRepository}. */
@Repository
class CustomerProfileRepositoryAdapter implements CustomerProfileRepository {

    private final CustomerProfileJpaRepository jpa;

    CustomerProfileRepositoryAdapter(CustomerProfileJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public CustomerProfile save(CustomerProfile profile) {
        return jpa.save(profile);
    }

    @Override
    public Optional<CustomerProfile> findById(UUID userId) {
        return jpa.findById(userId);
    }
}
