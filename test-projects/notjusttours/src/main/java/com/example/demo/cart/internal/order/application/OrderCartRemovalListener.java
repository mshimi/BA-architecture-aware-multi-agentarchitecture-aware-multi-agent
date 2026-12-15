package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.cart.domain.CartEvent;
import com.example.demo.cart.internal.external.PaymentsGateway;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A cart item the customer removed dies out of every order still holding it — the order expires, and a live
 * payment session on it is cancelled so the stale checkout tab cannot pay for a line-up that no longer exists.
 *
 * <p>{@code AFTER_COMMIT} on purpose (A13): this used to run as a plain {@code @EventListener} inside the
 * cart-removal transaction, so a slow Stripe cancel delayed the customer's item removal and a gateway
 * exception could abort it outright — the tail wagging the dog. Now the removal commits on its own; the
 * orders then expire in this listener's own narrow transaction, and the Stripe cancels run last, outside any
 * transaction, best-effort (a failed cancel leaves a session that dies at {@code payUntil}, and a payment
 * through it lands in the late-payment path).
 */
@Component
class OrderCartRemovalListener {

    private static final Logger log = LoggerFactory.getLogger(OrderCartRemovalListener.class);

    private final OrderRepository orders;
    private final PaymentsGateway payments;
    private final TransactionTemplate tx;

    OrderCartRemovalListener(OrderRepository orders, PaymentsGateway payments,
            PlatformTransactionManager txManager) {
        this.orders = orders;
        this.payments = payments;
        this.tx = new TransactionTemplate(txManager);
        // REQUIRES_NEW is load-bearing: an AFTER_COMMIT callback still sits in the COMPLETED transaction's
        // context, and a REQUIRED template would join it — running the expiry writes in a transaction that
        // already ended, silently committing nothing.
        this.tx.setPropagationBehavior(
                org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // fallbackExecution: a removal published outside any transaction (a test, a future code path) must
    // still be handled — immediately then, after the commit otherwise.
    @TransactionalEventListener(fallbackExecution = true)
    void on(CartEvent.ItemRemoved event) {
        List<String> sessionsToCancel = tx.execute(status -> {
            List<String> refs = new ArrayList<>();
            for (Order order : orders.findActiveHoldingAnyOf(event.ownerId(), List.of(event.cartItemId()))) {
                if (order.status() == OrderStatus.AWAITING_PAYMENT && order.paymentIntentRef() != null) {
                    refs.add(order.paymentIntentRef());
                }
                order.expire();
                orders.save(order);
            }
            return refs;
        });
        for (String sessionRef : sessionsToCancel == null ? List.<String>of() : sessionsToCancel) {
            try {
                payments.cancelSession(sessionRef);
            } catch (RuntimeException e) {
                log.warn("Could not cancel payment session {} for an order holding removed item {}: {}",
                        sessionRef, event.cartItemId(), e.toString());
            }
        }
    }
}
