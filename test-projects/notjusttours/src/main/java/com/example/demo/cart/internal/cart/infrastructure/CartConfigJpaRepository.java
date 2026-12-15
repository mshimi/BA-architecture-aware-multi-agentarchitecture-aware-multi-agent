package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.cart.internal.cart.domain.CartConfig;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository over the {@code cart_configs} table. Package-private — reached via the adapter. */
interface CartConfigJpaRepository extends JpaRepository<CartConfig, UUID> {

    /** The most recently created configuration, or empty when none has been stored. */
    Optional<CartConfig> findTopByOrderByCreatedAtDesc();
}