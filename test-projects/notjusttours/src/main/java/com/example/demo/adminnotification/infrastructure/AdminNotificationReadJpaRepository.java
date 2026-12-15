package com.example.demo.adminnotification.infrastructure;

import com.example.demo.adminnotification.domain.AdminNotificationRead;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data store for {@link AdminNotificationRead} receipts — package-private. */
interface AdminNotificationReadJpaRepository extends JpaRepository<AdminNotificationRead, UUID> {

    boolean existsByAdminIdAndNotificationId(UUID adminId, UUID notificationId);

    @Query("select r.notificationId from AdminNotificationRead r "
            + "where r.adminId = :adminId and r.notificationId in :ids")
    List<UUID> readIdsAmong(@Param("adminId") UUID adminId, @Param("ids") Collection<UUID> ids);
}
