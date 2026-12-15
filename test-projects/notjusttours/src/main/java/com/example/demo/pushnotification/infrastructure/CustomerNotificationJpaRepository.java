package com.example.demo.pushnotification.infrastructure;

import com.example.demo.pushnotification.domain.CustomerNotification;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data store for {@link CustomerNotification} — package-private. */
interface CustomerNotificationJpaRepository extends JpaRepository<CustomerNotification, UUID> {

    /** A recipient's notifications, newest first. */
    List<CustomerNotification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId, Pageable pageable);

    /** A recipient's unread notifications ({@code read_at is null}), newest first. */
    List<CustomerNotification> findByRecipientIdAndReadAtIsNullOrderByCreatedAtDesc(UUID recipientId, Pageable pageable);

    /** How many of a recipient's notifications are still unread ({@code read_at is null}). */
    long countByRecipientIdAndReadAtIsNull(UUID recipientId);

    /**
     * Flip up to {@code cap} of the recipient's unread notifications to read in one statement (newest first, matching
     * what the unread list shows). Native because JPQL bulk updates cannot bound the row count.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            update customer_notifications set read_at = :readAt
            where id in (select id from customer_notifications
                         where recipient_id = :recipientId and read_at is null
                         order by created_at desc
                         limit :cap)
            """, nativeQuery = true)
    int markAllRead(@Param("recipientId") UUID recipientId, @Param("readAt") Instant readAt, @Param("cap") int cap);
}
