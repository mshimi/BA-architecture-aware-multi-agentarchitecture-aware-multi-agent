package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.internal.shared.OwnerType;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Domain repository (port) for the DB-managed {@link CartItem}s. The cart itself is not persisted — a user's cart
 * is simply their items — so it is assembled by loading the owner's active items ({@link #findAllActiveByOwner}).
 * An adapter under {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface CartItemRepository {

    CartItem save(CartItem item);

    /** All of an owner's active (non-expired) cart items — i.e. their cart. */
    List<CartItem> findAllActiveByOwner(UUID ownerId, OwnerType ownerType);

    /**
     * As {@link #findAllActiveByOwner}, but locking the matched rows for the duration of the transaction so that
     * concurrent checkouts for one owner serialize instead of both opening an order over the same items. Only
     * checkout needs this; every read-only path uses the unlocked variant.
     */
    List<CartItem> findAllActiveByOwnerForUpdate(UUID ownerId, OwnerType ownerType);

    /** Persist a group of items together (e.g. the whole cart), returning the saved items. */
    List<CartItem> saveAll(Collection<CartItem> items);
}
