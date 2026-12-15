package com.example.demo.fulfilment.internal.external;

import com.example.demo.cart.PaidOrder;
import com.example.demo.cart.PaidOrders;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code cart} module's read-only {@link PaidOrders} snapshot port — the single
 * place this module reads a paid order for fulfilment. Thin by design; the {@link PaidOrder} DTO is already
 * fulfilment-shaped.
 */
@Component("fulfilmentCartGateway")
public class CartGateway {

    private final PaidOrders paidOrders;

    CartGateway(PaidOrders paidOrders) {
        this.paidOrders = paidOrders;
    }

    /** The paid order to fulfil, or empty when it is unknown or not (yet) PAID. */
    public Optional<PaidOrder> paidOrder(UUID orderId) {
        return paidOrders.snapshot(orderId);
    }
}
