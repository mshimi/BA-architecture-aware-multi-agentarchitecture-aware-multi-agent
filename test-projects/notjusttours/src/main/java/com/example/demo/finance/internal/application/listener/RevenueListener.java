package com.example.demo.finance.internal.application.listener;

import com.example.demo.finance.internal.domain.revenue.Revenue;
import com.example.demo.finance.internal.domain.revenue.RevenueRepository;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Opens a booking's revenue the moment fulfilment says the booking exists — Stripe collected the money when
 * the order was paid, so from its first breath the booking has money sitting at Stripe waiting to be brought
 * home. The booking's later lifecycle (closing, reopening, blocking) never touches revenue: it changes
 * nothing about a charge already made. Only the accountant moves a revenue on, by recording the received
 * transfer ({@code Payout}) and marking the revenues it covered.
 *
 * <p>{@code @ApplicationModuleListener} — async, its own transaction, retried on failure. Idempotent by the
 * unique booking reference: a redelivered event finds the revenue already there and does nothing.
 *
 * <p>The event carries the order identity and checkout session; the payment-intent id and payment method the
 * Stripe dashboard shows are the payment module's facts, read through its port ({@code settlementFor}) —
 * best-effort, so a missing settlement leaves those two fields empty rather than blocking the revenue.
 */
@Component
class RevenueListener {

    private static final Logger log = LoggerFactory.getLogger(RevenueListener.class);

    private final RevenueRepository revenues;
    private final java.time.Clock clock;
    private final PaymentGateway payments;

    RevenueListener(RevenueRepository revenues, PaymentGateway payments, java.time.Clock clock) {
        this.clock = clock;
        this.revenues = revenues;
        this.payments = payments;
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.BookingCreated event) {
        if (revenues.findByBookingReference(event.reference()).isPresent()) {
            return; // redelivered — the revenue already exists
        }
        PaymentGateway.Settlement settlement = event.paymentId() == null ? null
                : payments.settlementFor(event.paymentId()).orElse(null);
        Revenue.TransactionRef transaction = new Revenue.TransactionRef(event.orderId(), event.orderReference(),
                event.orderItemId(), event.paymentId(),
                settlement == null ? null : settlement.paymentIntentId(),
                settlement == null ? null : settlement.paymentMethod());
        revenues.save(Revenue.collectable(event.reference(), event.sales(), event.netSalesEur(),
                transaction, event.createdAt() == null ? clock.instant() : event.createdAt()));
        log.info("Revenue collectable for {} — {} (net {} EUR, transaction {})", event.reference(),
                event.sales(), event.netSalesEur(), transaction.paymentIntentId());
    }

    /**
     * Cash actually went back to the customer — the collectable EUR of that booking's revenue shrinks, or
     * the payout sums would never reconcile again. Idempotent per {@code refundRef} inside the aggregate. A
     * booking with no revenue predates the revenue records; the warning keeps the gap visible.
     *
     * <p>A refund naming no booking is a DASHBOARD-made one — Stripe knows the charge and therefore the
     * order, never the booking. Where that order has exactly one revenue there is nothing to attribute, so
     * it reflects automatically; several revenues under one order genuinely need a human (the
     * {@code PAYMENT_MISMATCH} alert raised beside this event is that person's queue), because splitting
     * a lump refund across bookings is a decision, not a lookup.
     */
    @ApplicationModuleListener
    void on(com.example.demo.payment.PaymentEvent.Refunded event) {
        if (event.bookingReference() == null) {
            reflectByOrder(event);
            return;
        }
        revenues.findByBookingReference(event.bookingReference()).ifPresentOrElse(revenue -> {
            revenue.refunded(event.refundRef(),
                    event.actualEur() == null ? null : event.actualEur().amount(), event.occurredAt());
            revenues.save(revenue);
        }, () -> log.warn("Refund {} of {} has no revenue to reflect it (pre-revenue-era booking)",
                event.refundRef(), event.bookingReference()));
    }

    /** The order-only path — attribute where the order has one revenue; leave the rest to the alert. */
    private void reflectByOrder(com.example.demo.payment.PaymentEvent.Refunded event) {
        if (event.orderId() == null) {
            log.warn("Refund {} names neither booking nor order — not reflected in any revenue",
                    event.refundRef());
            return;
        }
        java.util.List<Revenue> underOrder = revenues.findByOrderId(event.orderId());
        if (underOrder.size() != 1) {
            log.warn("Refund {} names only order {} which has {} revenues — attribution needs a human "
                    + "(see the PAYMENT_MISMATCH alert)", event.refundRef(), event.orderId(),
                    underOrder.size());
            return;
        }
        Revenue revenue = underOrder.get(0);
        revenue.refunded(event.refundRef(),
                event.actualEur() == null ? null : event.actualEur().amount(), event.occurredAt());
        revenues.save(revenue);
        log.info("Dashboard refund {} reflected on {} (sole revenue of order {})", event.refundRef(),
                revenue.bookingReference(), event.orderId());
    }
}
