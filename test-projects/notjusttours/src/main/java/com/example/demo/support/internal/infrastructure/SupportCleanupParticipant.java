package com.example.demo.support.internal.infrastructure;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class SupportCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final NamedParameterJdbcTemplate jdbc;

    public SupportCleanupParticipant(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String moduleId() {
        return "support";
    }

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id, Set.of()));
        jdbc.query("""
                select user_id as account_id
                from support_tickets where user_id in (:ids)
                union
                select created_by as account_id
                from support_tickets where created_by in (:ids)
                union
                select author_user_id as account_id
                from support_ticket_messages where author_user_id in (:ids)
                """, Map.of("ids", ids), rs -> {
                    reasons.put(rs.getObject("account_id", UUID.class),
                            Set.of("SUPPORT_HISTORY"));
                });
        return Map.copyOf(reasons);
    }

    @Override
    public void deleteSignupData(UUID accountId) {
        // Support conversations must survive account cleanup.
    }
}
