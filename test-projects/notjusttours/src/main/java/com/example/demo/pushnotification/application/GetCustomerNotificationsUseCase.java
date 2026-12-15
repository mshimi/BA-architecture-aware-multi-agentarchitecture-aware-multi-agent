package com.example.demo.pushnotification.application;

import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads a customer's notifications for the notification centre — the recent list, the unread list, and the unread
 * count (the badge). The list endpoints are bounded to {@value #LIMIT}; a customer with more paginates or clears them.
 */
@UseCase
@Transactional(readOnly = true)
public class GetCustomerNotificationsUseCase {

    /** Cap on the recent / unread lists — the notification-centre dropdown shows a bounded page. */
    private static final int LIMIT = 10;

    private final CustomerNotificationRepository notifications;

    GetCustomerNotificationsUseCase(CustomerNotificationRepository notifications) {
        this.notifications = notifications;
    }

    /** The recipient's most recent notifications, newest first (at most {@value #LIMIT}). */
    public List<CustomerNotification> recent(UUID recipientId) {
        return notifications.findForRecipient(recipientId, 0, LIMIT);
    }

    /** The recipient's unread notifications, newest first (at most {@value #LIMIT}). */
    public List<CustomerNotification> unread(UUID recipientId) {
        return notifications.findUnreadForRecipient(recipientId, 0, LIMIT);
    }

    /** How many unread notifications the recipient has — the badge count. */
    public long unreadCount(UUID recipientId) {
        return notifications.countUnread(recipientId);
    }
}
