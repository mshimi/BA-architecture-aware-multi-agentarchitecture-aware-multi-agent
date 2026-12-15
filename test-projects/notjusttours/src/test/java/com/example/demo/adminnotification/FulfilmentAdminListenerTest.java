package com.example.demo.adminnotification;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminNotificationRepository;
import com.example.demo.adminnotification.domain.AdminPayload;
import com.example.demo.fulfilment.RideEvent;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;

/**
 * A restated flight lands on the ops desk: the change never moves the pickup by itself, so the alert is
 * what keeps the re-timing question from depending on whoever typed the change remembering to ask it.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
class FulfilmentAdminListenerTest {

    @Autowired
    AdminNotificationRepository notifications;

    @Test
    void aChangedFlightRaisesTheOpsAlert(Scenario scenario) {
        UUID rideId = UUID.randomUUID();
        UUID watcher = UUID.randomUUID(); // reads the broadcast feed; any admin following the type sees it

        scenario.publish(new RideEvent.FlightChanged("BKG-FLY01", rideId, UUID.randomUUID(), Instant.now()))
                .andWaitForStateChange(() -> notifications
                        .recentForAdmin(watcher, java.util.Set.of(AdminEventType.FLIGHT_CHANGED), 50).stream()
                        .filter(notification -> notification.payload() instanceof AdminPayload.FlightChanged flight
                                && rideId.equals(flight.rideId()))
                        .findFirst()
                        .orElse(null))
                .andVerify(notification -> {
                    AdminPayload.FlightChanged payload = (AdminPayload.FlightChanged) notification.payload();
                    assertThat(payload.reference()).isEqualTo("BKG-FLY01");
                });
    }
}
