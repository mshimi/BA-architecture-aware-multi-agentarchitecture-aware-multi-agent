package com.example.demo.cart;

import java.util.Optional;
import java.util.UUID;

/**
 * Pull port for ON-REQUEST orders — the {@link PaidOrders} pattern applied to the request branch
 * (docs/features/on-request-booking.md): the {@code OrderEvent}s ({@code ConfirmationRequested},
 * {@code RequestAccepted}, …) carry only the order id, and the email / admin-notification / supplier surfaces
 * pull this frozen snapshot back to describe the request without reaching into the cart module's aggregates.
 */
public interface RequestedOrders {

    /**
     * The request snapshot of {@code orderId}, or empty when the order does not exist or never reached the
     * request branch. Present in every post-submit state (awaiting answer, confirmed, declined, expired) so a
     * late consumer — a retried event, the lapse mail — still gets its data.
     */
    Optional<RequestedOrder> snapshot(UUID orderId);
}
