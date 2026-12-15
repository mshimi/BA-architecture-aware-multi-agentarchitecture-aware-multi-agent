package com.example.demo.cart;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only snapshot port for fulfilment: the frozen, settled view of a PAID order. The {@code booking} module
 * calls this (behind its ACL gateway) when it receives {@link OrderEvent.Paid} — the thin event carries only the
 * order id; the data needed to mint bookings is pulled through here. Never exposes the live aggregates.
 */
public interface PaidOrders {

    /** The snapshot for {@code orderId}, or empty when the order is unknown or not (yet) PAID. */
    Optional<PaidOrder> snapshot(UUID orderId);
}
