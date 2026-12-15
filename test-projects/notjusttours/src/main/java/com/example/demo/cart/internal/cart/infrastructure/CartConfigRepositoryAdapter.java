package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.cart.internal.cart.domain.CartConfig;
import com.example.demo.cart.internal.cart.domain.CartConfigRepository;
import org.springframework.stereotype.Repository;

/**
 * Adapts the {@link CartConfigJpaRepository} to the domain {@link CartConfigRepository} port. The active config is
 * the most recently created row; {@link #findActiveOrDefault()} returns it, or the built-in
 * {@link CartConfig#defaultConfig() default} when none has been persisted yet.
 */
@Repository
class CartConfigRepositoryAdapter implements CartConfigRepository {

    private final CartConfigJpaRepository jpa;

    CartConfigRepositoryAdapter(CartConfigJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public CartConfig findActiveOrDefault() {
        return jpa.findTopByOrderByCreatedAtDesc().orElseGet(CartConfig::defaultConfig);
    }

    @Override
    public CartConfig save(CartConfig cartConfig) {

        if(cartConfig.id().equals(CartConfig.defaultConfig().id()) ) {
            return CartConfig.defaultConfig();
        }

        return jpa.save(cartConfig);
    }
}