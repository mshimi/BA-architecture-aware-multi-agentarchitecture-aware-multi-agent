package com.example.demo.adminnotification.listeners;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminNotificationCreated;
import com.example.demo.adminnotification.domain.AdminSubscription;
import com.example.demo.adminnotification.domain.AdminSubscriptionRepository;
import com.example.demo.adminnotification.web.AdminPushRegistry;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Pushes a freshly-created broadcast admin notification to the live SSE streams of the connected admins who follow its
 * type. Reacts to {@link AdminNotificationCreated} at {@link TransactionPhase#AFTER_COMMIT} (like the customer push
 * listener): the push reflects a committed row and is not persisted, so the whole payload never has to fit
 * {@code event_publication}'s {@code varchar(255)}. Only <em>connected</em> admins are considered — the durable
 * per-admin feed (REST) back-fills the rest.
 */
@Component
class AdminNotificationPushListener {

    private final AdminPushRegistry registry;
    private final AdminSubscriptionRepository subscriptions;

    AdminNotificationPushListener(AdminPushRegistry registry, AdminSubscriptionRepository subscriptions) {
        this.registry = registry;
        this.subscriptions = subscriptions;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(AdminNotificationCreated event) {
        for (UUID adminId : registry.connectedAdminIds()) {
            if (adminId.equals(event.actorAdminId())) {
                continue; // don't notify the admin whose own action raised this
            }
            if (follows(adminId, event.type())) {
                registry.pushTo(adminId, event.type(), event);
            }
        }
    }

    private boolean follows(UUID adminId, AdminEventType type) {
        Set<AdminEventType> followed = subscriptions.findByAdmin(adminId)
                .map(AdminSubscription::following).orElse(AdminEventType.DEFAULTS);
        return followed.contains(type);
    }
}
