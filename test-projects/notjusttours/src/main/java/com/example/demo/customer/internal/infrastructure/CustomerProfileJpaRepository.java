package com.example.demo.customer.internal.infrastructure;

import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link CustomerProfile}. Package-private — used only by the adapter. */
interface CustomerProfileJpaRepository extends JpaRepository<CustomerProfile, UUID> {
}
