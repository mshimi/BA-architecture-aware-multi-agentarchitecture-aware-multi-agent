package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.internal.shared.OwnerType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A user's cart — <strong>not</strong> a persistent aggregate and with <strong>no row of its own in the
 * database</strong>. It is just an in-memory collection of that user's {@link CartItem}s (keyed by owner),
 * assembled from the item rows so all of a user's valid items can be managed together. The items are the
 * DB-managed entities ({@code cart_items}); the cart is only a convenience grouping over them.
 */
public class Cart {

    private final UUID ownerId;
    private final OwnerType ownerType;
    private final List<CartItem> items;
    public final CartConfig config;

    private Cart(UUID ownerId, OwnerType ownerType, List<CartItem> items, CartConfig config) {
        this.ownerId = ownerId;
        this.ownerType = ownerType;
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
        this.config = config;
    }

    /** An empty cart for an owner, under the given limits. */
    public static Cart empty(UUID ownerId, OwnerType ownerType, CartConfig config) {
        return new Cart(ownerId, ownerType, new ArrayList<>(), config);
    }

    /** An empty cart for an owner, under the built-in default limits. */
    public static Cart empty(UUID ownerId, OwnerType ownerType) {
        return empty(ownerId, ownerType, CartConfig.defaultConfig());
    }

    /** A cart wrapping the owner's existing items (as loaded from the item store), under the given limits. */
    public static Cart of(UUID ownerId, OwnerType ownerType, List<CartItem> items, CartConfig config) {
        return new Cart(ownerId, ownerType, items, config);
    }

    /** A cart wrapping the owner's existing items, under the built-in default limits. */
    public static Cart of(UUID ownerId, OwnerType ownerType, List<CartItem> items) {
        return of(ownerId, ownerType, items, CartConfig.defaultConfig());
    }

    /** The items currently in the cart (a read-only snapshot) — e.g. to persist the cart. */
    public List<CartItem> items() {
        return List.copyOf(items);
    }

    /**
     * Add a newly created item to the cart, enforcing the {@link CartConfig} limits: no duplicate, the total item
     * count and the per-kind count for the item's type. Throws a {@link CartException} if a rule would be violated.
     */
    public void addNewItem(CartItem item) {
        Objects.requireNonNull(item, "item must not be null");
        if (isDuplicate(item)) {
            throw new CartException.DuplicateItem();
        }
        if (items.size() >= config.maxElements()) {
            throw new CartException.CartFull(config.maxElements());
        }
        if (item instanceof ExcursionCartItem && countOf(ExcursionCartItem.class) >= config.maxExcursionItems()) {
            throw new CartException.TooManyExcursions(config.maxExcursionItems());
        }
        if (item instanceof TransferCartItem && countOf(TransferCartItem.class) >= config.maxTransferItems()) {
            throw new CartException.TooManyTransfers(config.maxTransferItems());
        }
        items.add(item);
        item.onAddedToCart();
    }

    /**
     * Remove the item with {@code itemId} from this cart — the aggregate entry point for removal (callers go
     * through the cart, never a standalone-loaded item). Soft-deletes the matched item ({@link CartItem#remove()}),
     * returning it so the use case can persist the change. The item is <strong>left in this cart's collection</strong>
     * so a following {@code save} (which persists {@link #items()}) writes the soft delete and publishes the
     * {@link CartEvent.ItemRemoved} event. Returns empty when no active item with that id is in the cart.
     */
    public Optional<CartItem> removeItem(UUID itemId, java.time.Instant at) {
        Objects.requireNonNull(itemId, "itemId must not be null");
        Optional<CartItem> match = items.stream().filter(item -> item.id().equals(itemId)).findFirst();
        match.ifPresent(item -> item.remove(at));
        return match;
    }

    private long countOf(Class<? extends CartItem> kind) {
        return items.stream().filter(kind::isInstance).count();
    }

    /** Whether an item equal by booking selection is already in the cart (see {@link CartItem#equals(Object)}). */
    private boolean isDuplicate(CartItem item) {
        return items.contains(item);
    }

    public CartConfig config() {
        return config;
    }
}
