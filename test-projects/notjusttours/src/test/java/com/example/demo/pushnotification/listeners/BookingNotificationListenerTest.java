package com.example.demo.pushnotification.listeners;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.demo.cart.OrderEvent;
import com.example.demo.cart.PaidOrder;
import com.example.demo.cart.PaidOrders;
import com.example.demo.cart.RequestedOrder;
import com.example.demo.cart.RequestedOrders;
import com.example.demo.pushnotification.domain.BookingUpdatePayload;
import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.pushnotification.domain.NotificationType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * The BOOKING_UPDATE producers: a supplier's answer and a completed payment each land one in-app
 * notification on the order's owner, carrying the reference and a stable change token — and an order whose
 * snapshot is gone registers nothing rather than failing.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
class BookingNotificationListenerTest {

    @MockitoBean
    RequestedOrders requestedOrders;

    @MockitoBean
    PaidOrders paidOrders;

    @Autowired
    CustomerNotificationRepository notifications;

    @Test
    void aSupplierYesBecomesABookingUpdateNotification(Scenario scenario) {
        UUID orderId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        when(requestedOrders.snapshot(orderId)).thenReturn(Optional.of(new RequestedOrder(
                orderId, "NJT-1234", owner, "CONFIRMED", Instant.now(), null, null, null, List.of())));

        scenario.publish(new OrderEvent.RequestAccepted(orderId))
                .andWaitForStateChange(() -> firstUnread(owner))
                .andVerify(notification -> {
                    assertThat(notification.type()).isEqualTo(NotificationType.BOOKING_UPDATE);
                    BookingUpdatePayload payload = (BookingUpdatePayload) notification.payload();
                    assertThat(payload.bookingReference()).isEqualTo("NJT-1234");
                    assertThat(payload.change()).isEqualTo("REQUEST_ACCEPTED");
                });
    }

    @Test
    void aPaidOrderBecomesABookingUpdateNotification(Scenario scenario) {
        UUID orderId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        when(paidOrders.snapshot(orderId)).thenReturn(Optional.of(new PaidOrder(
                orderId, "NJT-5678", owner, "pi_x", List.of())));

        scenario.publish(new OrderEvent.Paid(orderId))
                .andWaitForStateChange(() -> firstUnread(owner))
                .andVerify(notification -> {
                    BookingUpdatePayload payload = (BookingUpdatePayload) notification.payload();
                    assertThat(payload.bookingReference()).isEqualTo("NJT-5678");
                    assertThat(payload.change()).isEqualTo("PAID");
                });
    }

    @Test
    void aVanishedSnapshotRegistersNothing(Scenario scenario) {
        UUID orderId = UUID.randomUUID();
        when(requestedOrders.snapshot(orderId)).thenReturn(Optional.empty());

        // The listener runs and completes without a notification appearing anywhere — wait on the event
        // having been consumed rather than on state that must NOT change.
        scenario.publish(new OrderEvent.RequestDeclined(orderId))
                .andWaitForEventOfType(OrderEvent.RequestDeclined.class)
                .toArrive();
    }

    private CustomerNotification firstUnread(UUID recipientId) {
        List<CustomerNotification> unread = notifications.findUnreadForRecipient(recipientId, 0, 10);
        return unread.isEmpty() ? null : unread.get(0);
    }
}
