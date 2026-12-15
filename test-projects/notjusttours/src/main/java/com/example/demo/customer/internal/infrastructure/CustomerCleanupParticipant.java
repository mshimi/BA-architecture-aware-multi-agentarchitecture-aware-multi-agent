package com.example.demo.customer.internal.infrastructure;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CustomerCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final NamedParameterJdbcTemplate jdbc;

    public CustomerCleanupParticipant(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String moduleId() {
        return "customer";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id, Set.of("CUSTOMER_PROFILE_MISSING")));
        jdbc.query("""
                select user_id, created_at from customer_profiles
                where user_id in (:ids)
                """, Map.of("ids", ids), rs -> {
                    UUID id = rs.getObject("user_id", UUID.class);
                    reasons.put(id, rs.getTimestamp("created_at") == null
                            ? Set.of("REGISTRATION_TIME_MISSING") : Set.of());
                });
        return Map.copyOf(reasons);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteSignupData(UUID accountId) {
        int removed = jdbc.update(
                "delete from customer_profiles where user_id = :id",
                Map.of("id", accountId));
        if (removed != 1) {
            throw new IllegalStateException("Customer profile changed during cleanup.");
        }
    }
}
