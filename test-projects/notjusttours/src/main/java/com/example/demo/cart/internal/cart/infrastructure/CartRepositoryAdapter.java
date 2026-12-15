package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartConfig;
import com.example.demo.cart.internal.cart.domain.CartConfigRepository;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.cart.domain.CartRepository;
import com.example.demo.cart.internal.shared.OwnerType;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Implements the {@link CartRepository} port by composing the item and config repositories: a cart is not a stored
 * row but the owner's active {@link CartItem}s ({@link CartItemRepository}) grouped under the active
 * {@link CartConfig} ({@link CartConfigRepository}). Saving a cart persists its items.
 */
@Repository
class CartRepositoryAdapter implements CartRepository {

    private final CartItemRepository cartItems;
    private final CartConfigRepository cartConfigs;

    CartRepositoryAdapter(CartItemRepository cartItems, CartConfigRepository cartConfigs) {
        this.cartItems = cartItems;
        this.cartConfigs = cartConfigs;
    }

    @Override
    public Cart save(Cart cart) {
        cartItems.saveAll(cart.items());
        cartConfigs.save(cart.config());
        return cart;
    }

    @Override
    public Cart getByUserIdAndType(UUID userId, OwnerType type) {

        List<CartItem> items = cartItems.findAllActiveByOwner(userId, type);
        CartConfig config = cartConfigs.findActiveOrDefault();
        return Cart.of(userId, type, items, config);
    }

    @Override
    public Cart getByUserIdAndTypeForUpdate(UUID userId, OwnerType type) {
        List<CartItem> items = cartItems.findAllActiveByOwnerForUpdate(userId, type);
        CartConfig config = cartConfigs.findActiveOrDefault();
        return Cart.of(userId, type, items, config);
    }
}