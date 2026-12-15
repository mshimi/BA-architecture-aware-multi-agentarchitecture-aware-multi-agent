package com.example.demo.pushnotification.listeners;

import com.example.demo.cart.OrderEvent;
import com.example.demo.cart.PaidOrders;
import com.example.demo.cart.RequestedOrders;
import com.example.demo.pushnotification.application.RegisterCustomerNotificationUseCase;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Produces the {@code BOOKING_UPDATE} in-app notifications — the bell's answer to the moments a customer is
 * actually waiting on: the supplier answered their request (yes or no) and the payment went through. Each
 * event carries only the order id; the reference and owner are pulled back through the cart module's
 * snapshot ports, exactly like the mail listeners do. The {@code change} is a stable token (the frontend
 * translates it), never prose.
 *
 * <p>An order whose snapshot cannot be found (a torn-down test fixture, a redelivery after purge) registers
 * nothing rather than failing — the mail on the same event is the guaranteed channel; the bell is the
 * best-effort echo.
 */
@Component
class BookingNotificationListener {

    private final RegisterCustomerNotificationUseCase register;
    private final RequestedOrders requestedOrders;
    private final PaidOrders paidOrders;

    BookingNotificationListener(RegisterCustomerNotificationUseCase register, RequestedOrders requestedOrders,
            PaidOrders paidOrders) {
        this.register = register;
        this.requestedOrders = requestedOrders;
        this.paidOrders = paidOrders;
    }

    @ApplicationModuleListener
    void on(OrderEvent.RequestAccepted event) {
        requested(event.orderId(), "REQUEST_ACCEPTED");
    }

    @ApplicationModuleListener
    void on(OrderEvent.RequestDeclined event) {
        requested(event.orderId(), "REQUEST_DECLINED");
    }

    @ApplicationModuleListener
    void on(OrderEvent.Paid event) {
        paidOrders.snapshot(event.orderId()).ifPresent(order -> register.execute(
                new RegisterCustomerNotificationUseCase.BookingUpdate(
                        order.ownerId(), null, order.reference(), "PAID")));
    }

    private void requested(UUID orderId, String change) {
        requestedOrders.snapshot(orderId).ifPresent(order -> register.execute(
                new RegisterCustomerNotificationUseCase.BookingUpdate(
                        order.ownerId(), null, order.reference(), change)));
    }
}
