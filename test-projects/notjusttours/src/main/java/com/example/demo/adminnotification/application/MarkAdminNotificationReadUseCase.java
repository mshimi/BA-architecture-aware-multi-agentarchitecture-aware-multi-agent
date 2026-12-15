package com.example.demo.adminnotification.application;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminNotification;
import com.example.demo.adminnotification.domain.AdminNotificationReadRepository;
import com.example.demo.adminnotification.domain.AdminNotificationRepository;
import com.example.demo.adminnotification.domain.AdminSubscription;
import com.example.demo.adminnotification.domain.AdminSubscriptionRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marks admin notifications read for a given admin (read state is per-admin — a receipt). Supports marking one, or
 * marking all currently-unread followed notifications read ("mark all as read"), the latter bounded to
 * {@value #MARK_ALL_CAP} per call.
 */
@UseCase
public class MarkAdminNotificationReadUseCase {

    /** Safety cap on a single "mark all read" so a huge backlog can't write an unbounded batch of receipts. */
    private static final int MARK_ALL_CAP = 500;

    private final AdminNotificationReadRepository receipts;
    private final AdminNotificationRepository notifications;
    private final AdminSubscriptionRepository subscriptions;

    MarkAdminNotificationReadUseCase(AdminNotificationReadRepository receipts,
            AdminNotificationRepository notifications, AdminSubscriptionRepository subscriptions) {
        this.receipts = receipts;
        this.notifications = notifications;
        this.subscriptions = subscriptions;
    }

    /** Mark one notification read for the admin (idempotent). */
    @Transactional
    public void markRead(UUID adminId, UUID notificationId) {
        receipts.markRead(adminId, notificationId);
    }

    /** Mark all the admin's currently-unread followed notifications read (up to {@value #MARK_ALL_CAP}). */
    @Transactional
    public void markAllRead(UUID adminId) {
        Set<AdminEventType> followed = subscriptions.findByAdmin(adminId)
                .map(AdminSubscription::following).orElse(AdminEventType.DEFAULTS);
        var ids = notifications.unreadForAdmin(adminId, followed, MARK_ALL_CAP).stream()
                .map(AdminNotification::id).toList();
        receipts.markRead(adminId, ids);
    }
}
