package com.example.demo.fulfilment.internal.infrastructure;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class FulfilmentCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final NamedParameterJdbcTemplate jdbc;

    public FulfilmentCleanupParticipant(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String moduleId() {
        return "fulfilment";
    }

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id, Set.of()));
        jdbc.query("""
                select distinct owner_id from fulfilment_bookings
                where owner_id in (:ids)
                """, Map.of("ids", ids), rs -> {
                    reasons.put(rs.getObject("owner_id", UUID.class),
                            Set.of("BOOKING_HISTORY"));
                });
        return Map.copyOf(reasons);
    }

    @Override
    public void deleteSignupData(UUID accountId) {
        // Booking history is protected, never disposable signup data.
    }
}
