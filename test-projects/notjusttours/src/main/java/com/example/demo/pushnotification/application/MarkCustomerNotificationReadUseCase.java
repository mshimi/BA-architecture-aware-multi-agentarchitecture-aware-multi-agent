package com.example.demo.pushnotification.application;

import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.shared.annotations.UseCase;
import java.time.Instant;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marks a customer's notifications read — one by id, or everything currently unread ("mark all as read", bounded to
 * {@value #MARK_ALL_CAP} per call like the admin side). This is what makes the unread badge go back down.
 *
 * <p>The single-notification path verifies the notification belongs to the caller before touching it — the URL id is
 * client-supplied, so without the check any customer could flip (harmlessly, but wrongly) another customer's read
 * state. A miss and a foreign id are indistinguishable to the caller: both report "not found".
 */
@UseCase
public class MarkCustomerNotificationReadUseCase {

    /** Safety cap on a single "mark all read" so a huge backlog can't turn one click into an unbounded write. */
    private static final int MARK_ALL_CAP = 500;

    private final CustomerNotificationRepository notifications;

    MarkCustomerNotificationReadUseCase(CustomerNotificationRepository notifications) {
        this.notifications = notifications;
    }

    /**
     * Mark one notification read for the recipient (idempotent — re-reading keeps the first read time). Returns
     * {@code false} when the notification does not exist <em>or</em> belongs to someone else.
     */
    @Transactional
    public boolean markRead(UUID recipientId, UUID notificationId) {
        return notifications.findById(notificationId)
                .filter(notification -> notification.recipientId().equals(recipientId))
                .map(notification -> {
                    notification.markRead();
                    notifications.save(notification);
                    return true;
                })
                .orElse(false);
    }

    /** Mark all the recipient's currently-unread notifications read (up to {@value #MARK_ALL_CAP}); returns how many. */
    @Transactional
    public int markAllRead(UUID recipientId) {
        return notifications.markAllRead(recipientId, Instant.now(), MARK_ALL_CAP);
    }
}
