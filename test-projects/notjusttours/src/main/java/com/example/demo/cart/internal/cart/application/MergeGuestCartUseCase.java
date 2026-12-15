package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves a guest's cart onto a customer account at sign-in / registration — the enabler for the
 * customers-only checkout: a visitor builds a cart as a guest, registers, and their items follow them so
 * they can check out. Reacts (via {@code CartMergeListener}) to the {@code security} module's
 * {@code GuestAuthenticated} event.
 *
 * <p>Each guest item is re-owned to the customer, skipping any that would duplicate an item already in the
 * customer's cart (same booking selection — {@link CartItem#equals}). Idempotent: once the guest has no items
 * (a redelivered event, or the merge already ran) it is a no-op.
 */
@UseCase
public class MergeGuestCartUseCase {

    private final CartItemRepository cartItems;

    MergeGuestCartUseCase(CartItemRepository cartItems) {
        this.cartItems = cartItems;
    }

    @Transactional
    public void execute(Command command) {
        List<CartItem> guestItems = cartItems.findAllActiveByOwner(command.guestId(), OwnerType.GUEST);
        if (guestItems.isEmpty()) {
            return;
        }
        List<CartItem> customerItems = cartItems.findAllActiveByOwner(command.userId(), OwnerType.CUSTOMER);
        List<CartItem> moved = guestItems.stream()
                .filter(guestItem -> customerItems.stream().noneMatch(guestItem::equals))
                .peek(guestItem -> guestItem.reassignToCustomer(command.userId()))
                .toList();
        if (!moved.isEmpty()) {
            cartItems.saveAll(moved); // each moved item raised its own CartEvent.ItemReassigned
        }
    }

    /** Merge the cart of {@code guestId} into the account {@code userId}. */
    public record Command(UUID guestId, UUID userId) {
    }
}
