package com.example.demo.email.external;

import com.example.demo.cart.RequestedOrder;
import com.example.demo.cart.RequestedOrders;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway to the {@code cart} module's order side — the only place this module pulls the
 * frozen {@link RequestedOrder} snapshot the on-request mails describe. The order events carry only the id
 * (Modulith payload discipline); the data is pulled at SEND time, so a retried event still mails what the
 * request looks like now.
 *
 * <p>Empty is ordinary — an order deleted since, or one that never reached the request branch. The caller
 * skips the send rather than failing the listener.
 */
@Component("emailOrdersGateway")
public class OrdersGateway {

    private final RequestedOrders orders;

    OrdersGateway(RequestedOrders orders) {
        this.orders = orders;
    }

    /** The request snapshot of {@code orderId}, or empty when there is nothing to describe. */
    public Optional<RequestedOrder> requestSnapshot(UUID orderId) {
        return orders.snapshot(orderId);
    }
}
