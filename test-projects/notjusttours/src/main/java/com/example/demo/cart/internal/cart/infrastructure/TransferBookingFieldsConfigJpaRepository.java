package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfig;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository over the {@code transfer_booking_fields_configs} table. Package-private — reached via the
 * adapter.
 */
interface TransferBookingFieldsConfigJpaRepository extends JpaRepository<TransferBookingFieldsConfig, UUID> {

    /** The most recently created configuration, or empty when none has been stored. */
    Optional<TransferBookingFieldsConfig> findTopByOrderByCreatedAtDesc();
}
