package com.example.demo.cart.internal.order.domain;

import com.example.demo.cart.Breakdown;
import java.util.UUID;

/**
 * The read-only view of a purchasable item as seen by an {@link Order}. A cart item implements this narrow
 * interface, so an order holds its items as {@code List<OrderItem>} and can only read them — it can never reach
 * in and mutate cart-specific state. Exposes just what the order needs: identity, the priced
 * {@link Breakdown} (to sum the charge total) and whether the item's booking fields are complete (the pay gate).
 */
public interface OrderItem {

    /** Identity — also the shared {@code cart_items} row id (the shared-row order model). */
    UUID id();

    /** The item's frozen priced breakdown (grand total etc.) — summed into the order's charge total. */
    Breakdown breakdown();

    /** Whether this item's booking fields are all filled + valid (true when it has none) — the step-2 gate. */
    boolean bookingComplete();
}
