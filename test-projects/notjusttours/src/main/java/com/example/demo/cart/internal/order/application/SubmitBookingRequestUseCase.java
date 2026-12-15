package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.cart.domain.CartConfigRepository;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.shared.annotations.UseCase;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The ON-REQUEST submit step ({@code POST /api/orders/{id}/request}): instead of paying, the customer sends
 * their CHECKOUT order to the supplier for confirmation — CHECKOUT → CONFIRMATION_REQUESTED, opening the
 * configured answer window (docs/features/on-request-booking.md §4).
 *
 * <p>Gates, mirroring the payment step's discipline: the order is the owner's, a request-order
 * ({@code confirmationRequired}), still in its checkout window, every item's booking fields are complete (the
 * supplier commits to a fully-described booking), and every line is still bookable (the same {@code liveCard}
 * freshness check payment runs — a stop-sale between add-to-cart and submit fails here, not in the supplier's
 * inbox). The item holds are renewed to cover the answer window, so the lines cannot silently drop out of the
 * order while the supplier is thinking; deliberately NOT counted against the checkout extension budget — this
 * is the request's own clock, not a checkout retry.
 *
 * <p>No seats are held and no payment session exists — the supplier's accept IS the availability commitment,
 * and bookability is re-proven at payment initiation anyway (§6.7).
 */
@UseCase
public class SubmitBookingRequestUseCase {

    private final OrderRepository orders;
    private final CartItemRepository cartItems;
    private final CartConfigRepository config;
    private final CatalogGateway catalog;
    private final java.time.Clock clock;

    SubmitBookingRequestUseCase(OrderRepository orders, CartItemRepository cartItems, CartConfigRepository config,
            CatalogGateway catalog, java.time.Clock clock) {
        this.orders = orders;
        this.cartItems = cartItems;
        this.config = config;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Transactional
    public void execute(UUID orderId, UUID ownerId) {
        Order order = orders.findDetailByIdAndOwner(orderId, ownerId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));

        // The same hard stale-line guard payment runs: a line whose excursion lost its live card cannot be
        // promised to a supplier. Whole-order, like every bookability refusal.
        List<UUID> stale = new ArrayList<>();
        for (OrderItem line : order.items()) {
            if (line instanceof ExcursionCartItem excursion
                    && catalog.liveCard(excursion.getExcursion().excursionId()).isEmpty()) {
                stale.add(line.id());
            }
        }
        if (!stale.isEmpty()) {
            throw new OrderException.ItemsNotBookable(stale);
        }

        Instant now = clock.instant();
        long answerMinutes = config.findActiveOrDefault().requestAnswerHours() * 60L;
        order.submitRequest(answerMinutes, now); // gates: request-order, CHECKOUT + valid, fields complete

        // Hold the lines for as long as the supplier may take to answer — outside the extension budget.
        List<CartItem> held = order.items().stream()
                .filter(CartItem.class::isInstance)
                .map(CartItem.class::cast)
                .toList();
        held.forEach(item -> item.renewHold(answerMinutes, now));
        cartItems.saveAll(held);

        orders.save(order);
    }
}
