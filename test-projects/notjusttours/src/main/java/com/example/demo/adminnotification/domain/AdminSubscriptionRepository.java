package com.example.demo.adminnotification.domain;

import java.util.Optional;
import java.util.UUID;

/** Persistence port for {@link AdminSubscription} — an admin's follow preferences (absent → the defaults apply). */
public interface AdminSubscriptionRepository {

    Optional<AdminSubscription> findByAdmin(UUID adminId);

    AdminSubscription save(AdminSubscription subscription);
}
