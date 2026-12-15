package com.example.demo.adminnotification.infrastructure;

import com.example.demo.adminnotification.domain.AdminSubscription;
import com.example.demo.adminnotification.domain.AdminSubscriptionRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link AdminSubscriptionRepository} over Spring Data JPA. */
@Repository
class AdminSubscriptionRepositoryAdapter implements AdminSubscriptionRepository {

    private final AdminSubscriptionJpaRepository jpa;

    AdminSubscriptionRepositoryAdapter(AdminSubscriptionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<AdminSubscription> findByAdmin(UUID adminId) {
        return jpa.findById(adminId);
    }

    @Override
    public AdminSubscription save(AdminSubscription subscription) {
        return jpa.save(subscription);
    }
}
