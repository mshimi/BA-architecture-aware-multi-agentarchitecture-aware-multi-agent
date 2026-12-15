package com.example.demo.adminnotification.infrastructure;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminNotification;
import com.example.demo.adminnotification.domain.AdminNotificationRepository;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** {@link AdminNotificationRepository} over Spring Data JPA. Empty follow sets short-circuit to no results. */
@Repository
class AdminNotificationRepositoryAdapter implements AdminNotificationRepository {

    private final AdminNotificationJpaRepository notifications;
    private final AdminNotificationReadJpaRepository reads;

    AdminNotificationRepositoryAdapter(AdminNotificationJpaRepository notifications,
            AdminNotificationReadJpaRepository reads) {
        this.notifications = notifications;
        this.reads = reads;
    }

    @Override
    public AdminNotification save(AdminNotification notification) {
        return notifications.save(notification);
    }

    @Override
    public List<AdminNotification> recentForAdmin(UUID adminId, Set<AdminEventType> followed, int limit) {
        if (followed.isEmpty()) {
            return List.of();
        }
        return notifications.findRecent(adminId, followed, PageRequest.of(0, limit));
    }

    @Override
    public List<AdminNotification> unreadForAdmin(UUID adminId, Set<AdminEventType> followed, int limit) {
        if (followed.isEmpty()) {
            return List.of();
        }
        return notifications.findUnread(adminId, followed, PageRequest.of(0, limit));
    }

    @Override
    public long countUnreadForAdmin(UUID adminId, Set<AdminEventType> followed) {
        return followed.isEmpty() ? 0L : notifications.countUnread(adminId, followed);
    }

    @Override
    public Set<UUID> readIdsAmong(UUID adminId, Collection<UUID> notificationIds) {
        return notificationIds.isEmpty() ? Set.of() : Set.copyOf(reads.readIdsAmong(adminId, notificationIds));
    }
}
