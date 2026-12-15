package com.example.demo.pushnotification.infrastructure;

import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** {@link CustomerNotificationRepository} over Spring Data JPA. */
@Repository
class CustomerNotificationRepositoryAdapter implements CustomerNotificationRepository {

    private final CustomerNotificationJpaRepository jpa;

    CustomerNotificationRepositoryAdapter(CustomerNotificationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public CustomerNotification save(CustomerNotification notification) {
        return jpa.save(notification);
    }

    @Override
    public Optional<CustomerNotification> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<CustomerNotification> findForRecipient(UUID recipientId, int page, int size) {
        return jpa.findByRecipientIdOrderByCreatedAtDesc(recipientId, PageRequest.of(page, size));
    }

    @Override
    public List<CustomerNotification> findUnreadForRecipient(UUID recipientId, int page, int size) {
        return jpa.findByRecipientIdAndReadAtIsNullOrderByCreatedAtDesc(recipientId, PageRequest.of(page, size));
    }

    @Override
    public long countUnread(UUID recipientId) {
        return jpa.countByRecipientIdAndReadAtIsNull(recipientId);
    }

    @Override
    public int markAllRead(UUID recipientId, Instant readAt, int cap) {
        return jpa.markAllRead(recipientId, readAt, cap);
    }
}
