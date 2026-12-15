package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartRepository;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads an owner's cart — the read counterpart to {@link AddCartItemUseCase}. Returns the {@link Cart} assembled
 * from the owner's active, unexpired items plus the active {@link com.example.demo.cart.internal.cart.domain.CartConfig};
 * an owner with no items gets an empty cart. Mapping to a display view (and currency conversion) is the web layer's job.
 */
@UseCase
@Transactional(readOnly = true)
public class GetCartUseCase {

    private final CartRepository cartRepository;

    GetCartUseCase(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    /** The cart for {@code userId} as a {@code ownerType} owner (guest or customer). */
    public Cart execute(UUID userId, OwnerType ownerType) {
        return cartRepository.getByUserIdAndType(userId, ownerType);
    }
}
