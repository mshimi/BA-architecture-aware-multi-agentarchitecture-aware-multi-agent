package com.example.demo.adminnotification.listeners;

import com.example.demo.adminnotification.application.RegisterAdminNotificationUseCase;
import com.example.demo.fulfilment.RideEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Alerts admins when a transfer's flight was restated: the change itself never moves the pickup — re-timing
 * the collection is ops' own act — so a moved flight with an unmoved pickup is exactly the state that
 * strands a customer at an airport. Previously this depended on whoever typed the change remembering.
 *
 * <p>Narrow subscription (the single variant, not the sealed {@code RideEvent} family), same as
 * {@code OrderAdminListener}: ordinary ride traffic must not write an {@code event_publication} row per
 * ignored delivery.
 */
@Component
class FulfilmentAdminListener {

    private final RegisterAdminNotificationUseCase register;

    FulfilmentAdminListener(RegisterAdminNotificationUseCase register) {
        this.register = register;
    }

    @ApplicationModuleListener
    void on(RideEvent.FlightChanged event) {
        register.flightChanged(event.reference(), event.rideId());
    }
}
