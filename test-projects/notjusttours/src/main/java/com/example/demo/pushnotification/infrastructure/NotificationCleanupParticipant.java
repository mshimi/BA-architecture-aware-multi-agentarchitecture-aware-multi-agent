package com.example.demo.pushnotification.infrastructure;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class NotificationCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final NamedParameterJdbcTemplate jdbc;

    public NotificationCleanupParticipant(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String moduleId() {
        return "pushnotification";
    }

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id, Set.of()));
        jdbc.query("""
                select distinct recipient_id from customer_notifications
                where recipient_id in (:ids)
                """, Map.of("ids", ids), rs -> {
                    reasons.put(rs.getObject("recipient_id", UUID.class),
                            Set.of("NOTIFICATION_HISTORY"));
                });
        return Map.copyOf(reasons);
    }

    @Override
    public void deleteSignupData(UUID accountId) {
        // Notification history is protected customer data.
    }
}
