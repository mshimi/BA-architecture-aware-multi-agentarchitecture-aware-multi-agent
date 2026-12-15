package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The customer withdraws their own booking request ({@code POST /api/orders/{id}/request/cancel}):
 * CONFIRMATION_REQUESTED | CONFIRMED → CANCELLED, before any money moves. Owner-scoped like every
 * storefront order mutation; the aggregate guards the states and raises
 * {@code OrderEvent.RequestWithdrawn}, which stands the supplier down (no answer needed — release any
 * capacity). The items release as their holds lapse, exactly like a decline.
 */
@UseCase
public class CancelBookingRequestUseCase {

    private final OrderRepository orders;
    private final java.time.Clock clock;

    CancelBookingRequestUseCase(OrderRepository orders, java.time.Clock clock) {
        this.orders = orders;
        this.clock = clock;
    }

    @Transactional
    public void execute(UUID orderId, UUID ownerId) {
        Order order = orders.findByIdAndOwner(orderId, ownerId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));
        java.time.Instant now = clock.instant();
        order.cancelRequest(now);
        // The withdrawn lines leave the cart for good — see AnswerBookingRequestUseCase.releaseLines.
        AnswerBookingRequestUseCase.releaseLines(order, now);
        orders.save(order);
    }
}
