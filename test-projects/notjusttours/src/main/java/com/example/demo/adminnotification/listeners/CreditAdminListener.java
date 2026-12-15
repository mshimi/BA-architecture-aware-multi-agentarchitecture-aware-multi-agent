package com.example.demo.adminnotification.listeners;

import com.example.demo.adminnotification.application.RegisterAdminNotificationUseCase;
import com.example.demo.credit.CreditEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Alerts admins when the credit ledger is right and a person still has to decide — an order paid after its
 * credit hold went back, or a cancellation's credit share that could not be traced to the lots that funded
 * it. Previously both existed only as log lines nobody was watching.
 *
 * <p>Reuses the {@code PAYMENT_MISMATCH} notification kind, exactly as {@link OrderAdminListener} does for
 * late payments: from an admin's point of view this is the same job — money and records disagree, find the
 * order, decide. The event's {@code reason} token rides in the payload's reason field, so the queue can
 * tell the situations apart without a new notification kind or any frontend work.
 */
@Component
class CreditAdminListener {

    private final RegisterAdminNotificationUseCase register;

    CreditAdminListener(RegisterAdminNotificationUseCase register) {
        this.register = register;
    }

    @ApplicationModuleListener
    void on(CreditEvent.PayoutRequested event) {
        register.payoutRequested(event.requestId(), event.customerId(), event.amount());
    }

    @ApplicationModuleListener
    void on(CreditEvent.OperatorReviewNeeded event) {
        register.paymentMismatch(event.orderId(), null, event.reason());
    }
}
