package com.example.demo.pushnotification.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for the {@link CustomerNotification} aggregate. */
public interface CustomerNotificationRepository {

    CustomerNotification save(CustomerNotification notification);

    Optional<CustomerNotification> findById(UUID id);

    /**
     * Mark all the recipient's currently-unread notifications read (at most {@code cap} per call), stamping
     * {@code readAt}. Set-based on purpose — a "mark all read" over a large backlog must not load and rewrite each row.
     * Already-read rows keep their original read time. Returns how many rows were flipped.
     */
    int markAllRead(UUID recipientId, Instant readAt, int cap);

    /** A recipient's notifications, newest first — one page. */
    List<CustomerNotification> findForRecipient(UUID recipientId, int page, int size);

    /** A recipient's <strong>unread</strong> notifications, newest first — one page. */
    List<CustomerNotification> findUnreadForRecipient(UUID recipientId, int page, int size);

    /** How many unread notifications the recipient has — the notification-centre badge count. */
    long countUnread(UUID recipientId);
}
