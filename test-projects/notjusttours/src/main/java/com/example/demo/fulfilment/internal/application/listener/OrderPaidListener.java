package com.example.demo.fulfilment.internal.application.listener;

import com.example.demo.cart.OrderEvent;
import com.example.demo.cart.PaidOrder;
import com.example.demo.fulfilment.internal.application.CreateBookingUseCase;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.external.CartGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The fulfilment trigger: on the cart module's {@link OrderEvent.Paid}, pull the frozen {@link PaidOrder}
 * snapshot through the {@link CartGateway} and mint one booking per line ({@link CreateBookingUseCase}).
 *
 * <p>The fulfilment module is the sole minter — the old {@code booking} module has been deleted, so there is no
 * longer a collision concern or a property gate.
 *
 * <p>Idempotent the same way the old listener is: an advisory lock on the order plus {@code existsByOrderId},
 * so a redelivered event is a no-op and a concurrent redelivery waits for the first to commit. A missing
 * snapshot throws, leaving the {@code event_publication} entry incomplete for the registry to retry.
 */
@Component("fulfilmentOrderPaidListener")
public class OrderPaidListener {

    private static final Logger log = LoggerFactory.getLogger(OrderPaidListener.class);

    private final BookingRepository bookings;
    private final CartGateway cart;
    private final CreateBookingUseCase createBooking;

    OrderPaidListener(BookingRepository bookings, CartGateway cart, CreateBookingUseCase createBooking) {
        this.bookings = bookings;
        this.cart = cart;
        this.createBooking = createBooking;
    }

    @ApplicationModuleListener
    void on(OrderEvent.Paid event) {
        bookings.lockForFulfilment(event.orderId());
        if (bookings.existsByOrderId(event.orderId())) {
            return; // idempotent — already fulfilled
        }
        PaidOrder order = cart.paidOrder(event.orderId())
                .orElseThrow(() -> new IllegalStateException(
                        "order " + event.orderId() + " raised Paid but no PAID snapshot is readable — will retry"));
        createBooking.execute(order);
        log.info("Fulfilled paid order {} — {} booking(s) created", event.orderId(), order.items().size());
    }
}
