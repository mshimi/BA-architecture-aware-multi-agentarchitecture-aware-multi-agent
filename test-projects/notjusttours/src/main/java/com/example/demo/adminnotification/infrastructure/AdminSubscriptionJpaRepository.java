package com.example.demo.adminnotification.infrastructure;

import com.example.demo.adminnotification.domain.AdminSubscription;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data store for {@link AdminSubscription} — package-private. */
interface AdminSubscriptionJpaRepository extends JpaRepository<AdminSubscription, UUID> {
}
