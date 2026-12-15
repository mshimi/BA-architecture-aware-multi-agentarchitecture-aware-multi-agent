package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.external.PromocodeGateway;
import com.example.demo.payment.PaymentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Turns a payment outcome into the order lifecycle. On {@link PaymentEvent.Succeeded} for an order still in its
 * payment window: mark it PAID (storing the processor fee) and — when a promo was applied — record the redemption
 * via the promocode port (a direct call, not an event, so the dependency stays one-directional). Marking PAID
 * raises {@code OrderEvent.Paid}, which the {@code booking} module consumes to mint the bookings — fulfilment is
 * not this module's concern. The purchased items drop out of the cart automatically (a PAID order excludes its
 * items from the cart query). A success landing on an order that is no longer awaiting payment is either a
 * duplicate delivery on an already-PAID order (harmless — the status guard swallows it) or a genuinely
 * <strong>late payment</strong> (superseded / expired, or past {@code payUntil}).
 *
 * <p>A late payment is refused <strong>permanently</strong>: the order is stamped
 * {@code latePaymentRefusedAt} (raising {@code OrderEvent.LatePaymentRefused} for the admin alert) and excluded from
 * the reconciliation work list from then on. That stamp is what makes the "needs ops refund" instruction safe to
 * follow — before it, reconciliation resurrected the order on the next restart because Stripe still reported the
 * session as paid (refunding does not un-complete a checkout session), and the customer kept both the refund and
 * the bookings. Lateness is judged by when the payment succeeded ({@code event.occurredAt()}), not by when this
 * listener runs, so a retried or delayed delivery of an on-time payment is still honoured.
 */
@Component
class OrderPaymentListener {

    private static final Logger log = LoggerFactory.getLogger(OrderPaymentListener.class);

    private final OrderRepository orders;
    private final PromocodeGateway promocode;
    private final java.time.Clock clock;

    OrderPaymentListener(OrderRepository orders, PromocodeGateway promocode, java.time.Clock clock) {
        this.orders = orders;
        this.promocode = promocode;
        this.clock = clock;
    }

    @ApplicationModuleListener
    void on(PaymentEvent.Succeeded event) {
        Order order = orders.findById(event.orderId()).orElse(null);
        if (order == null) {
            return;
        }
        if (order.status() == OrderStatus.PAID) {
            return; // duplicate delivery — already handled
        }
        // The window test uses when the payment actually succeeded, not when this listener happens to run: delivery
        // is asynchronous and may be retried, so Instant.now() would refuse an on-time payment for being reported
        // late.
        boolean withinWindow = order.status() == OrderStatus.AWAITING_PAYMENT
                && order.payUntil() != null && !event.occurredAt().isAfter(order.payUntil());
        if (!withinWindow) {
            log.warn("Late payment for order {} (status {}) — not marked paid; needs ops refund review",
                    order.id(), order.status());
            // Durable, not just a log line: reconciliation would otherwise find the session still paid at Stripe on
            // the next restart and fulfil the order, leaving the customer with both the refund and the bookings.
            order.refuseLatePayment(clock.instant());
            orders.save(order);
            return;
        }

        order.markPaid(event.fee(), clock.instant());
        orders.save(order);

        if (order.promoCodeId() != null) {
            promocode.recordRedemption(order.promoCodeId(), order.id(), order.ownerId(),
                    order.discountTotal(), order.paymentCurrency());
        }
    }

    @ApplicationModuleListener
    void on(PaymentEvent.Failed event) {
        orders.findById(event.orderId()).ifPresent(order -> {
            if (order.status() == OrderStatus.AWAITING_PAYMENT) {
                order.markPaymentFailed();
                orders.save(order);
            }
        });
    }
}
