package com.example.demo.adminnotification.listeners;

import com.example.demo.adminnotification.application.RegisterAdminNotificationUseCase;
import com.example.demo.payment.PaymentEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Turns an unreconciled payment into an admin alert. {@link PaymentEvent.Unreconciled} means the gateway took the
 * customer's money while the local record says the order is cancelled, failed, or unknown — the one payment outcome
 * the system cannot resolve on its own (see the payment module's F1). Before this listener existed the charge was
 * acknowledged with a 200 and left no trace anywhere.
 *
 * <p>Deliberately narrow: it subscribes to the single variant, not to {@code PaymentEvent}, so ordinary
 * {@code Succeeded}/{@code Failed} traffic does not write an {@code event_publication} row per ignored delivery.
 * {@code @ApplicationModuleListener} — async, own transaction, after commit.
 */
@Component
class PaymentAdminListener {

    private final RegisterAdminNotificationUseCase register;

    PaymentAdminListener(RegisterAdminNotificationUseCase register) {
        this.register = register;
    }

    @ApplicationModuleListener
    void on(PaymentEvent.Unreconciled event) {
        register.paymentMismatch(event.orderId(), event.sessionId(), event.reason());
    }
}
