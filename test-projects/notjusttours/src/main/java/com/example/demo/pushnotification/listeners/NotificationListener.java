package com.example.demo.pushnotification.listeners;

import com.example.demo.pushnotification.domain.CustomerNotificationCreated;
import com.example.demo.pushnotification.web.PushNotificationRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Pushes a freshly-created customer notification to the recipient's live SSE stream. Reacts to
 * {@link CustomerNotificationCreated} — registered by the aggregate and published by Spring Data when the notification
 * is saved — and fans it out through the {@link PushNotificationRegistry}.
 *
 * <p>Uses a {@link TransactionalEventListener} at {@link TransactionPhase#AFTER_COMMIT} (not
 * {@code @ApplicationModuleListener}) on purpose: the push must reflect a committed row, and — unlike a module
 * listener — it does not persist the event, so the whole {@code Payload} never has to fit
 * {@code event_publication.serialized_event}'s {@code varchar(255)}. The push is best-effort and node-local (an idle
 * customer with no open stream simply receives nothing).
 */
@Component
class NotificationListener {

    private final PushNotificationRegistry registry;

    NotificationListener(PushNotificationRegistry registry) {
        this.registry = registry;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(CustomerNotificationCreated event) {
        registry.push(event.recipientId(), event.type(), event);
    }
}
