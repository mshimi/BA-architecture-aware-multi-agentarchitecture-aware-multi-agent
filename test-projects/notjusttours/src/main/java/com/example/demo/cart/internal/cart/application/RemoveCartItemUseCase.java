package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartRepository;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Removes an item from an owner's cart — the delete counterpart to {@link AddCartItemUseCase}. Loads the owner's
 * {@link Cart} aggregate (so an item is only removable by its own owner) and removes through it
 * ({@link Cart#removeItem(UUID)}), never by loading the {@link CartItem} standalone. Removal is a
 * <strong>soft delete</strong>: the item's hold is expired so it leaves the active cart while its shared
 * {@code cart_items} row is kept, and a {@code CartEvent.ItemRemoved} is raised on save — an order-side listener
 * then invalidates any active order still holding the item (the shared-row order model). A missing item is the
 * only failure ({@link CartException.ItemNotFound}).
 */
@UseCase
@Transactional
public class RemoveCartItemUseCase {

    private final CartRepository cartRepository;
    private final java.time.Clock clock;

    RemoveCartItemUseCase(CartRepository cartRepository, java.time.Clock clock) {
        this.cartRepository = cartRepository;
        this.clock = clock;
    }

    /** Remove the owner's item by id; a {@link CartException.ItemNotFound} when it is not in the owner's active cart. */
    public Result<CartItem, CartException> execute(Command command) {
        Cart cart = cartRepository.getByUserIdAndType(command.userId(), command.ownerType());
        Optional<CartItem> removed = cart.removeItem(command.itemId(), clock.instant());
        if (removed.isEmpty()) {
            return Result.failure(new CartException.ItemNotFound(command.itemId()));
        }
        cartRepository.save(cart); // persists the soft delete + publishes CartEvent.ItemRemoved
        return Result.success(removed.get());
    }

    /** Which item to remove, and whose cart it must belong to. */
    public record Command(UUID userId, OwnerType ownerType, UUID itemId) {

        public Command {
            Objects.requireNonNull(userId, "userId must not be null");
            Objects.requireNonNull(ownerType, "ownerType must not be null");
            Objects.requireNonNull(itemId, "itemId must not be null");
        }
    }
}
