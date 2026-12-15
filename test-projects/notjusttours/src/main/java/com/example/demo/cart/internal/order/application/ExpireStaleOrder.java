package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.external.PaymentsGateway;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Expiring exactly one order.
 *
 * <p>A separate bean on purpose. The sweep used to be one transaction for the whole batch, so anything that
 * went wrong on one order rolled back every other order in the same tick — and the sweep would find the same
 * batch again a minute later and fail the same way, forever. One order per transaction means one bad order
 * costs one order.
 *
 * <p>The Stripe cancel happens AFTER the commit (A13): a database transaction must never wait on a network
 * call to Stripe — under Stripe latency the deliberately small pool drains. The order of truths is database
 * first, external cleanup second: a cancel that then fails leaves a dangling session that dies on its own at
 * {@code payUntil}, and a payment sneaking through it lands in the late-payment path — both handled; a
 * transaction stretched over a slow HTTP call is not.
 */
@Component
class ExpireStaleOrder {

    private static final Logger log = LoggerFactory.getLogger(ExpireStaleOrder.class);

    private final OrderRepository orders;
    private final PaymentsGateway gateway;
    private final TransactionTemplate tx;

    ExpireStaleOrder(OrderRepository orders, PaymentsGateway gateway, PlatformTransactionManager txManager) {
        this.orders = orders;
        this.gateway = gateway;
        this.tx = new TransactionTemplate(txManager);
    }

    void expire(UUID orderId) {
        // The transaction covers exactly the database work; what comes back is the session to cancel, if any.
        String sessionToCancel = tx.execute(status -> {
            Order order = orders.findById(orderId).orElse(null);
            if (order == null || !order.status().isActive()) {
                return null; // somebody got there first — paid, superseded, already expired
            }
            String ref = order.status() == OrderStatus.AWAITING_PAYMENT ? order.paymentIntentRef() : null;
            order.expire();
            orders.save(order);
            return ref;
        });
        if (sessionToCancel != null) {
            cancelSessionQuietly(orderId, sessionToCancel);
        }
    }

    /** Best-effort, after the commit — a failure is logged, never allowed to matter to the expiry itself. */
    private void cancelSessionQuietly(UUID orderId, String sessionRef) {
        try {
            gateway.cancelSession(sessionRef);
        } catch (RuntimeException e) {
            log.warn("Could not cancel the payment session for expired order {}: {}", orderId, e.toString());
        }
    }
}
