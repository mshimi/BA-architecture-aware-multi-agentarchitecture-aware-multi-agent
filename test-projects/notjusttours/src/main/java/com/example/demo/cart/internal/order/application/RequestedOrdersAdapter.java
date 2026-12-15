package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.RequestedOrder;
import com.example.demo.cart.RequestedOrders;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@link RequestedOrders} snapshot port — the request-branch twin of {@link PaidOrdersAdapter}: freezes an
 * on-request order into the surface-facing {@link RequestedOrder} DTO. No settlement (nothing was charged);
 * each line's money is its frozen breakdown total, and the supplier resolves through the live card exactly as
 * the paid path resolves it. Transfer lines cannot appear — transfers are always instant by design, and the
 * checkout partition puts only on-request excursion lines into a request-order.
 */
@Component
class RequestedOrdersAdapter implements RequestedOrders {

    private final OrderRepository orders;
    private final CatalogGateway catalog;

    RequestedOrdersAdapter(OrderRepository orders, CatalogGateway catalog) {
        this.orders = orders;
        this.catalog = catalog;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RequestedOrder> snapshot(UUID orderId) {
        return orders.findById(orderId)
                .filter(order -> order.confirmationRequired() && order.requestedAt() != null)
                .map(this::freeze);
    }

    private RequestedOrder freeze(Order order) {
        List<RequestedOrder.Line> lines = order.items().stream()
                .filter(ExcursionCartItem.class::isInstance)
                .map(ExcursionCartItem.class::cast)
                .map(this::toLine)
                .toList();
        return new RequestedOrder(order.id(), order.reference(), order.ownerId(), order.status().name(),
                order.requestedAt(), order.answerUntil(), order.confirmedUntil(), order.answerNote(), lines);
    }

    private RequestedOrder.Line toLine(ExcursionCartItem item) {
        var card = catalog.liveCard(item.getExcursion().excursionId());
        return new RequestedOrder.Line(item.id(), item.getExcursion().excursionId(), item.getExcursion().slug(),
                card.map(CatalogGateway.CardInfo::title).orElse(null),
                card.map(CatalogGateway.CardInfo::supplierId).orElse(null),
                item.getDeparture().date(), item.getDeparture().timeSlot(),
                item.getDeparture().zoneId(), item.getParty(), item.getBreakdown().grandTotal(),
                item.getPickupSnapshot(), item.getBookingFields());
    }
}
