package com.example.demo.adminnotification.application;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminNotification;
import com.example.demo.adminnotification.domain.AdminNotificationRepository;
import com.example.demo.adminnotification.domain.AdminSubscription;
import com.example.demo.adminnotification.domain.AdminSubscriptionRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads an admin's notification feed — the recent list (with read state), the unread list, and the unread count (the
 * badge). Each read is scoped to the event types the admin follows (their {@link AdminSubscription}, or the defaults
 * when they have none). Lists are bounded to {@value #LIMIT}.
 */
@UseCase
@Transactional(readOnly = true)
public class GetAdminNotificationsUseCase {

    private static final int LIMIT = 10;

    private final AdminNotificationRepository notifications;
    private final AdminSubscriptionRepository subscriptions;

    GetAdminNotificationsUseCase(AdminNotificationRepository notifications,
            AdminSubscriptionRepository subscriptions) {
        this.notifications = notifications;
        this.subscriptions = subscriptions;
    }

    /** The admin's most recent followed notifications, newest first — each flagged read/unread for this admin. */
    public List<AdminFeedItem> recent(UUID adminId) {
        Set<AdminEventType> followed = followed(adminId);
        List<AdminNotification> page = notifications.recentForAdmin(adminId, followed, LIMIT);
        Set<UUID> readIds = notifications.readIdsAmong(adminId, page.stream().map(AdminNotification::id).toList());
        return page.stream().map(n -> new AdminFeedItem(n, readIds.contains(n.id()))).toList();
    }

    /** The admin's unread followed notifications, newest first (all necessarily unread). */
    public List<AdminFeedItem> unread(UUID adminId) {
        return notifications.unreadForAdmin(adminId, followed(adminId), LIMIT).stream()
                .map(n -> new AdminFeedItem(n, false)).toList();
    }

    /** How many followed notifications the admin has not read — the badge count. */
    public long unreadCount(UUID adminId) {
        return notifications.countUnreadForAdmin(adminId, followed(adminId));
    }

    private Set<AdminEventType> followed(UUID adminId) {
        return subscriptions.findByAdmin(adminId).map(AdminSubscription::following).orElse(AdminEventType.DEFAULTS);
    }
}
