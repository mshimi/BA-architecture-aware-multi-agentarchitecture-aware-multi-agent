package com.example.demo.adminnotification.application;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminSubscription;
import com.example.demo.adminnotification.domain.AdminSubscriptionRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and edits an admin's follow preferences. An admin with no saved row follows {@link AdminEventType#DEFAULTS all
 * event types}; the first follow/unfollow materializes their row from that default, so their choice is remembered.
 */
@UseCase
public class ManageAdminSubscriptionsUseCase {

    private final AdminSubscriptionRepository subscriptions;

    ManageAdminSubscriptionsUseCase(AdminSubscriptionRepository subscriptions) {
        this.subscriptions = subscriptions;
    }

    /** The event types this admin currently follows (the defaults when they have never customized). */
    @Transactional(readOnly = true)
    public Set<AdminEventType> following(UUID adminId) {
        return subscriptions.findByAdmin(adminId).map(AdminSubscription::following).orElse(AdminEventType.DEFAULTS);
    }

    /** Follow an event type. */
    @Transactional
    public void follow(UUID adminId, AdminEventType type) {
        AdminSubscription subscription = subscriptions.findByAdmin(adminId)
                .orElseGet(() -> AdminSubscription.defaultFor(adminId));
        subscription.follow(type);
        subscriptions.save(subscription);
    }

    /** Unfollow an event type. */
    @Transactional
    public void unfollow(UUID adminId, AdminEventType type) {
        AdminSubscription subscription = subscriptions.findByAdmin(adminId)
                .orElseGet(() -> AdminSubscription.defaultFor(adminId));
        subscription.unfollow(type);
        subscriptions.save(subscription);
    }
}
