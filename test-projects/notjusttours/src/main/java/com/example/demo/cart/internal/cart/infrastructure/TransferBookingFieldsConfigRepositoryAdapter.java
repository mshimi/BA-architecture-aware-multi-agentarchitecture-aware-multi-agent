package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfig;
import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfigRepository;
import org.springframework.stereotype.Repository;

/**
 * Adapts the {@link TransferBookingFieldsConfigJpaRepository} to the domain
 * {@link TransferBookingFieldsConfigRepository} port. The active config is the most recently created row;
 * {@link #findActiveOrDefault()} returns it, or the built-in {@link TransferBookingFieldsConfig#defaultConfig()
 * default} when none has been persisted yet. Saving the built-in default is a no-op (it is never stored).
 */
@Repository
class TransferBookingFieldsConfigRepositoryAdapter implements TransferBookingFieldsConfigRepository {

    private final TransferBookingFieldsConfigJpaRepository jpa;

    TransferBookingFieldsConfigRepositoryAdapter(TransferBookingFieldsConfigJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TransferBookingFieldsConfig findActiveOrDefault() {
        return jpa.findTopByOrderByCreatedAtDesc().orElseGet(TransferBookingFieldsConfig::defaultConfig);
    }

    @Override
    public TransferBookingFieldsConfig save(TransferBookingFieldsConfig config) {
        if (config.isDefault()) {
            return TransferBookingFieldsConfig.defaultConfig();
        }
        return jpa.save(config);
    }
}
