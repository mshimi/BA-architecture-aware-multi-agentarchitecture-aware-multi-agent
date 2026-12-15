package com.example.demo.credit.internal.infrastructure;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CreditCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final NamedParameterJdbcTemplate jdbc;

    public CreditCleanupParticipant(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String moduleId() {
        return "credit";
    }

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id, new HashSet<>()));
        jdbc.query("""
                select customer_id, 'CREDIT_HISTORY' as reason
                from customer_credit_accounts where customer_id in (:ids)
                union
                select customer_id, 'PAYOUT_HISTORY' as reason
                from credit_payout_requests where customer_id in (:ids)
                """, Map.of("ids", ids), rs -> {
                    reasons.get(rs.getObject("customer_id", UUID.class))
                            .add(rs.getString("reason"));
                });
        reasons.replaceAll((id, values) -> Set.copyOf(values));
        return Map.copyOf(reasons);
    }

    @Override
    public void deleteSignupData(UUID accountId) {
        // Credit and payout history must survive account cleanup.
    }
}
