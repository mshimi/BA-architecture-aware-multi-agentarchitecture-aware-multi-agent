package com.example.demo.pushnotification.listeners;

import com.example.demo.fulfilment.RideEvent;
import com.example.demo.fulfilment.TripEvent;
import com.example.demo.language.Language;
import com.example.demo.pushnotification.application.RegisterCustomerNotificationUseCase;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Produces the {@code PICKUP_INFO} in-app notification beside the pickup-details MAIL the email module
 * already sends on the same events — the mail is the guaranteed channel, the bell is the glanceable echo
 * for a customer who has the site open. Fires for trips and rides alike, and for corrections as much as
 * first announcements, for the same reason the mail does: the notification states the time as it now stands.
 */
@Component
class PickupNotificationListener {

    private final RegisterCustomerNotificationUseCase register;

    PickupNotificationListener(RegisterCustomerNotificationUseCase register) {
        this.register = register;
    }

    @ApplicationModuleListener
    void on(TripEvent.PickupTimeSet event) {
        pickup(event.ownerId(), event.reference(), event.pickupAt(), event.pickupPoint());
    }

    @ApplicationModuleListener
    void on(RideEvent.PickupTimeSet event) {
        pickup(event.ownerId(), event.reference(), event.pickupAt(), event.pickupPoint());
    }

    private void pickup(UUID ownerId, String reference, LocalDateTime pickupAt,
            Translated<String> pickupPoint) {
        register.execute(new RegisterCustomerNotificationUseCase.PickupInfo(
                ownerId, null, reference, pickupAt, pointText(pickupPoint)));
    }

    /** The pickup place as one displayable string — English first, else any translation, else null. */
    private static String pointText(Translated<String> pickupPoint) {
        if (pickupPoint == null) {
            return null;
        }
        return pickupPoint.getExact(Language.ENGLISH)
                .orElseGet(() -> pickupPoint.raw().values().stream().findFirst().orElse(null));
    }
}
