package com.example.demo.adminnotification.listeners;

import com.example.demo.cart.OrderEvent;
import com.example.demo.adminnotification.application.RegisterAdminNotificationUseCase;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Alerts admins when an order refused a payment that arrived after its payment window (cart A3). The customer was
 * charged and will get nothing, so someone has to refund them — previously that instruction existed only as a log
 * line that nobody was watching.
 *
 * <p>Reuses the {@code PAYMENT_MISMATCH} notification kind: from an admin's point of view this is the same job as
 * the payment module's unreconciled charge — find the charge by its session reference and decide refund or fulfil.
 * Narrow subscription (the single variant, not the sealed {@code OrderEvent} family) so ordinary order traffic does
 * not write an {@code event_publication} row per ignored delivery.
 *
 * <p>Also the ops safety net of the ON-REQUEST flow: a submitted booking request raises
 * {@code BOOKING_REQUEST}, because in v1 the supplier answers by email and an admin must enter it — a request
 * nobody sees is a request that expires on a customer who was promised an answer. The event carries only the
 * order id; the reference and deadline are pulled from the {@code RequestedOrders} snapshot at write time.
 */
@Component
class OrderAdminListener {

    private final RegisterAdminNotificationUseCase register;
    private final com.example.demo.cart.RequestedOrders requestedOrders;

    OrderAdminListener(RegisterAdminNotificationUseCase register,
            com.example.demo.cart.RequestedOrders requestedOrders) {
        this.register = register;
        this.requestedOrders = requestedOrders;
    }

    @ApplicationModuleListener
    void on(OrderEvent.LatePaymentRefused event) {
        register.paymentMismatch(event.orderId(), event.paymentSessionRef(), "late-payment-refused");
    }

    @ApplicationModuleListener
    void on(OrderEvent.ConfirmationRequested event) {
        var snapshot = requestedOrders.snapshot(event.orderId()).orElse(null);
        register.bookingRequest(event.orderId(),
                snapshot == null ? null : snapshot.reference(),
                snapshot == null || snapshot.answerUntil() == null ? null : snapshot.answerUntil().toString());
    }

    /** The §6.5 nudge — same desk, same shape, flagged as a reminder so the feed reads "still unanswered". */
    @ApplicationModuleListener
    void on(OrderEvent.ConfirmationDeadlineApproaching event) {
        var snapshot = requestedOrders.snapshot(event.orderId()).orElse(null);
        register.bookingRequest(event.orderId(),
                snapshot == null ? null : snapshot.reference(),
                snapshot == null || snapshot.answerUntil() == null ? null : snapshot.answerUntil().toString(),
                true);
    }
}
