package com.example.demo.cart.internal.logging;

import com.example.demo.cart.OrderEvent;
import com.example.demo.cart.internal.cart.domain.CartEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Narrates the cart → order flow in the log. A cross-cutting, read-only observer of the cart module's named
 * domain events — the event record names are the log labels, so the log reads as the domain story
 * ({@code CartItemAdded … OrderCreated … OrderPaid}); the booking module narrates the fulfilment half.
 * Synchronous ({@code @EventListener}, not the async {@code @ApplicationModuleListener}) because logging is
 * best-effort observability, not a unit of work — it needs no separate transaction, retry, or
 * {@code event_publication} bookkeeping.
 */
@Component("cartDomainFlowLogger")
class DomainFlowLogger {

    private static final Logger log = LoggerFactory.getLogger("com.example.demo.cart.flow");

    @EventListener
    void onCart(CartEvent event) {
        switch (event) {
            case CartEvent.ItemAdded e ->
                    log.info("CartItemAdded item={} owner={} ({})", e.cartItemId(), e.ownerId(), e.ownerType());
            case CartEvent.ItemReassigned e ->
                    log.info("CartItemReassigned item={} from={} to={}", e.cartItemId(), e.fromOwnerId(),
                            e.toUserId());
            case CartEvent.ItemRemoved e ->
                    log.info("CartItemRemoved item={} owner={}", e.cartItemId(), e.ownerId());
        }
    }

    @EventListener
    void onOrder(OrderEvent event) {
        switch (event) {
            case OrderEvent.Created e -> log.info("OrderCreated order={}", e.orderId());
            case OrderEvent.Paid e -> log.info("OrderPaid order={}", e.orderId());
            case OrderEvent.Superseded e ->
                    log.info("OrderSuperseded order={} by={}", e.orderId(), e.supersededByOrderId());
            case OrderEvent.Expired e -> log.info("OrderExpired order={}", e.orderId());
            case OrderEvent.PaymentFailed e -> log.info("OrderPaymentFailed order={}", e.orderId());
            case OrderEvent.LatePaymentRefused e ->
                    log.warn("OrderLatePaymentRefused order={} session={} — customer charged, owed a refund",
                            e.orderId(), e.paymentSessionRef());
            case OrderEvent.ConfirmationRequested e ->
                    log.info("OrderConfirmationRequested order={}", e.orderId());
            case OrderEvent.ConfirmationDeadlineApproaching e ->
                    log.info("OrderConfirmationDeadlineApproaching order={} — supplier still silent", e.orderId());
            case OrderEvent.RequestAccepted e -> log.info("OrderRequestAccepted order={}", e.orderId());
            case OrderEvent.RequestDeclined e -> log.info("OrderRequestDeclined order={}", e.orderId());
            case OrderEvent.RequestLapsed e ->
                    log.info("OrderRequestLapsed order={} — supplier accepted, customer never paid", e.orderId());
            case OrderEvent.RequestWithdrawn e ->
                    log.info("OrderRequestWithdrawn order={} — customer cancelled before paying", e.orderId());
        }
    }
}
