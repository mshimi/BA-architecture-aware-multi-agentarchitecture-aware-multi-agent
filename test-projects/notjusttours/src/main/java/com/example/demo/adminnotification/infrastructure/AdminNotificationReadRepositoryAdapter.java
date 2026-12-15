package com.example.demo.adminnotification.infrastructure;

import com.example.demo.adminnotification.domain.AdminNotificationRead;
import com.example.demo.adminnotification.domain.AdminNotificationReadRepository;
import java.util.Collection;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

/** {@link AdminNotificationReadRepository} over Spring Data JPA — idempotent receipt writes. */
@Repository
class AdminNotificationReadRepositoryAdapter implements AdminNotificationReadRepository {

    private final AdminNotificationReadJpaRepository reads;

    AdminNotificationReadRepositoryAdapter(AdminNotificationReadJpaRepository reads) {
        this.reads = reads;
    }

    @Override
    public void markRead(UUID adminId, UUID notificationId) {
        if (reads.existsByAdminIdAndNotificationId(adminId, notificationId)) {
            return;
        }
        try {
            reads.save(AdminNotificationRead.of(adminId, notificationId));
        } catch (DataIntegrityViolationException raced) {
            // A concurrent mark-read won the unique (admin_id, notification_id) — already read, nothing to do.
        }
    }

    @Override
    public void markRead(UUID adminId, Collection<UUID> notificationIds) {
        for (UUID notificationId : notificationIds) {
            markRead(adminId, notificationId);
        }
    }
}
