package com.example.demo.adminnotification.infrastructure;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminNotification;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data store for {@link AdminNotification} (the broadcast records) — package-private. */
interface AdminNotificationJpaRepository extends JpaRepository<AdminNotification, UUID> {

    @Query("""
            select n from AdminNotification n
            where n.type in :followed
              and (n.actorAdminId is null or n.actorAdminId <> :adminId)
            order by n.createdAt desc""")
    List<AdminNotification> findRecent(@Param("adminId") UUID adminId,
            @Param("followed") Collection<AdminEventType> followed, Pageable pageable);

    @Query("""
            select n from AdminNotification n
            where n.type in :followed
              and (n.actorAdminId is null or n.actorAdminId <> :adminId)
              and n.id not in (select r.notificationId from AdminNotificationRead r where r.adminId = :adminId)
            order by n.createdAt desc""")
    List<AdminNotification> findUnread(@Param("adminId") UUID adminId,
            @Param("followed") Collection<AdminEventType> followed, Pageable pageable);

    @Query("""
            select count(n) from AdminNotification n
            where n.type in :followed
              and (n.actorAdminId is null or n.actorAdminId <> :adminId)
              and n.id not in (select r.notificationId from AdminNotificationRead r where r.adminId = :adminId)""")
    long countUnread(@Param("adminId") UUID adminId, @Param("followed") Collection<AdminEventType> followed);
}
