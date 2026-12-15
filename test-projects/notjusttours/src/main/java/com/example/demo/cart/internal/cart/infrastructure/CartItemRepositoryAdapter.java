package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.shared.OwnerType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Adapts the {@link CartItemJpaRepository} to the domain {@link CartItemRepository} port. Persistence is at the
 * item level ({@code cart_items}); the cart itself is assembled in memory from an owner's active items.
 */
@Repository
class CartItemRepositoryAdapter implements CartItemRepository {

    private final CartItemJpaRepository jpa;
    private final java.time.Clock clock;

    CartItemRepositoryAdapter(CartItemJpaRepository jpa, java.time.Clock clock) {
        this.jpa = jpa;
        this.clock = clock;
    }

    @Override
    public CartItem save(CartItem item) {
        return jpa.save(item);
    }

    @Override
    public List<CartItem> findAllActiveByOwner(UUID ownerId, OwnerType ownerType) {
        return jpa.findActiveByOwner(ownerId, ownerType.name(), clock.instant());
    }

    @Override
    public List<CartItem> findAllActiveByOwnerForUpdate(UUID ownerId, OwnerType ownerType) {
        return jpa.findActiveByOwnerForUpdate(ownerId, ownerType.name(), clock.instant());
    }

    @Override
    public List<CartItem> saveAll(Collection<CartItem> items) {
        return jpa.saveAll(items);
    }
}