package com.example.demo.adminnotification.domain;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Persistence port for {@link AdminNotification} (the broadcast records) and the per-admin feed reads over them. All
 * reads are scoped to the {@code followed} event types the caller resolved for the admin (empty set → the admin
 * follows nothing → no results).
 */
public interface AdminNotificationRepository {

    AdminNotification save(AdminNotification notification);

    /** The admin's most recent followed-type notifications (excluding ones they raised), newest first — one page. */
    List<AdminNotification> recentForAdmin(UUID adminId, Set<AdminEventType> followed, int limit);

    /** The followed-type notifications this admin has not read yet, newest first — one bounded page. */
    List<AdminNotification> unreadForAdmin(UUID adminId, Set<AdminEventType> followed, int limit);

    /** How many followed-type notifications this admin has not read — the badge count. */
    long countUnreadForAdmin(UUID adminId, Set<AdminEventType> followed);

    /** Which of the given notification ids this admin has already read — to mark read-state on a fetched page. */
    Set<UUID> readIdsAmong(UUID adminId, Collection<UUID> notificationIds);
}
