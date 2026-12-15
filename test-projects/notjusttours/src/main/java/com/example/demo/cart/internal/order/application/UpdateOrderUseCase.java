package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The small editing operations on a CHECKOUT order: remove the promo, change the payment currency, and fill an
 * item's booking fields (step 2). Each loads the owner-scoped order, guards editability on the aggregate, and
 * saves. Filling reuses the item's own {@link ExcursionCartItem#fillBookingFields} (the shared row), with the same
 * record-not-reject semantics as the cart fill endpoint.
 */
@UseCase
public class UpdateOrderUseCase {

    private final OrderRepository orders;
    private final java.time.Clock clock;

    UpdateOrderUseCase(OrderRepository orders, java.time.Clock clock) {
        this.orders = orders;
        this.clock = clock;
    }

    @Transactional
    public void removePromo(UUID orderId, UUID ownerId) {
        Order order = require(orderId, ownerId);
        order.removePromo(clock.instant());
        orders.save(order);
    }

    @Transactional
    public void changeCurrency(UUID orderId, UUID ownerId, Currency currency) {
        Order order = require(orderId, ownerId);
        order.changeCurrency(currency, clock.instant());
        orders.save(order);
    }

    @Transactional
    public void enableCredit(UUID orderId, UUID ownerId) {
        Order order = require(orderId, ownerId);
        order.enableCredit(clock.instant());
        orders.save(order);
    }

    @Transactional
    public void disableCredit(UUID orderId, UUID ownerId) {
        Order order = require(orderId, ownerId);
        order.disableCredit(clock.instant());
        orders.save(order);
    }

    /** Fill one order item's booking fields (records answers; validity is derived, not gated here). */
    @Transactional
    public void fillBookingFields(UUID orderId, UUID ownerId, UUID itemId,
            List<BookingFields.AnswerInput> answers) {
        Order order = require(orderId, ownerId);
        if (order.status() != OrderStatus.CHECKOUT || !order.isValid(clock.instant())) {
            throw new OrderException.NotEditable(orderId);
        }
        OrderItem line = order.items().stream()
                .filter(item -> item.id().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new OrderException.NotFound(itemId));
        if (line instanceof CartItem item) {
            item.fillBookingFields(answers); // no-op for a kind without fields
            orders.save(order); // cascades the shared item row
        }
    }

    private Order require(UUID orderId, UUID ownerId) {
        return orders.findByIdAndOwner(orderId, ownerId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));
    }
}
