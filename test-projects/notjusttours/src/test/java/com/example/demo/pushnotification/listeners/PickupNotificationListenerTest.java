package com.example.demo.pushnotification.listeners;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.fulfilment.TripEvent;
import com.example.demo.language.Language;
import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.pushnotification.domain.NotificationType;
import com.example.demo.pushnotification.domain.PickupInfoPayload;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;

/**
 * The PICKUP_INFO producer: a set (or corrected) pickup time lands an in-app notification beside the mail,
 * with the pickup place flattened to one displayable string (English first).
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
class PickupNotificationListenerTest {

    @Autowired
    CustomerNotificationRepository notifications;

    @Test
    void aSetPickupTimeBecomesAPickupInfoNotification(Scenario scenario) {
        UUID owner = UUID.randomUUID();
        LocalDateTime pickupAt = LocalDateTime.of(2026, 10, 4, 7, 40);

        scenario.publish(new TripEvent.PickupTimeSet("NJT-9012", owner, pickupAt,
                        new Translated<>(Map.of(Language.ENGLISH, "Hotel lobby", Language.GERMAN, "Hotellobby")),
                        Instant.now()))
                .andWaitForStateChange(() -> firstUnread(owner))
                .andVerify(notification -> {
                    assertThat(notification.type()).isEqualTo(NotificationType.PICKUP_INFO);
                    PickupInfoPayload payload = (PickupInfoPayload) notification.payload();
                    assertThat(payload.bookingReference()).isEqualTo("NJT-9012");
                    assertThat(payload.pickupAt()).isEqualTo(pickupAt);
                    assertThat(payload.pickupPoint()).isEqualTo("Hotel lobby"); // English wins
                });
    }

    private CustomerNotification firstUnread(UUID recipientId) {
        List<CustomerNotification> unread = notifications.findUnreadForRecipient(recipientId, 0, 10);
        return unread.isEmpty() ? null : unread.get(0);
    }
}
