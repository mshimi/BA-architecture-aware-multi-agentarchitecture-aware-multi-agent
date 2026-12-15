package com.example.demo.promocode.internal.infrastructure;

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
public class PromoCodeCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final NamedParameterJdbcTemplate jdbc;

    public PromoCodeCleanupParticipant(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String moduleId() {
        return "promocode";
    }

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id, new HashSet<>()));
        jdbc.query("""
                select c.account_id, 'PROMO_ASSIGNMENT' as reason
                from unnest(cast(array[:ids] as uuid[])) as c(account_id)
                where exists (
                    select 1 from promo_codes p
                    where p.customer_ids @> jsonb_build_array(cast(c.account_id as text))
                )
                union
                select customer_id as account_id, 'PROMO_REDEMPTION' as reason
                from promo_code_redemptions where customer_id in (:ids)
                """, Map.of("ids", ids), rs -> {
                    reasons.get(rs.getObject("account_id", UUID.class))
                            .add(rs.getString("reason"));
                });
        reasons.replaceAll((id, values) -> Set.copyOf(values));
        return Map.copyOf(reasons);
    }

    @Override
    public void deleteSignupData(UUID accountId) {
        // Assigned promotions and redemption history must remain intact.
    }
}
