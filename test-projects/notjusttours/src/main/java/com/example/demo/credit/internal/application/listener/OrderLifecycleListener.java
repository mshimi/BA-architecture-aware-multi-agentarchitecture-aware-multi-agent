package com.example.demo.credit.internal.application.listener;

import com.example.demo.cart.OrderEvent;
import com.example.demo.credit.internal.application.SpendCredit;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * A hold follows its order's fate.
 *
 * <p><strong>This is why release is an event and not a call.</strong> Five places in cart had to remember to
 * give a hold back, and one of them — the listener that expires orders when a cart item is removed — did not,
 * despite its javadoc claiming it mirrored the others. A release the caller must remember is a release one
 * caller forgets. Here there is nowhere to forget it: every path that kills an order already publishes,
 * because the aggregate registers the event itself.
 *
 * <p>Redeeming moved for the same reason and one more. It used to run inside the payment listener's
 * transaction, so a credit failure rolled the whole handler back <em>after</em> {@code markPaid} — the order
 * never saved, {@code OrderEvent.Paid} never published, the customer charged with no bookings minted, and
 * Modulith retrying it forever. A credit failure must not be able to unmake a payment.
 */
@Component
class OrderLifecycleListener {

    private final SpendCredit credit;

    OrderLifecycleListener(SpendCredit credit) {
        this.credit = credit;
    }

    /** Paid — the hold becomes a spend, and the lots it drew on split. */
    @ApplicationModuleListener
    void on(OrderEvent.Paid event) {
        credit.spendFor(event.orderId(), null);
    }

    /** The validity window closed unpaid. */
    @ApplicationModuleListener
    void on(OrderEvent.Expired event) {
        credit.releaseFor(event.orderId(), "order expired unpaid");
    }

    /** A newer checkout over the same items displaced it. */
    @ApplicationModuleListener
    void on(OrderEvent.Superseded event) {
        credit.releaseFor(event.orderId(), "order superseded by a newer checkout");
    }

    /** The card was declined, or the session was cancelled. */
    @ApplicationModuleListener
    void on(OrderEvent.PaymentFailed event) {
        credit.releaseFor(event.orderId(), "payment failed");
    }

    /**
     * Paid at the gateway after the window closed, and refused.
     *
     * <p>The customer is owed a refund and gets no bookings, so the hold has to go back — otherwise their
     * credit stays committed to an order that will never complete.
     */
    @ApplicationModuleListener
    void on(OrderEvent.LatePaymentRefused event) {
        credit.releaseFor(event.orderId(), "payment arrived after the window closed and was refused");
    }
}
