package com.example.demo.cart.internal.shared;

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
public class CartCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final NamedParameterJdbcTemplate jdbc;

    public CartCleanupParticipant(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String moduleId() {
        return "cart";
    }

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id, new HashSet<>()));
        jdbc.query("""
                select owner_id, 'CART_HISTORY' as reason
                from cart_items where owner_id in (:ids)
                union
                select owner_id, 'ORDER_HISTORY' as reason
                from orders where owner_id in (:ids)
                """, Map.of("ids", ids), rs -> {
                    reasons.get(rs.getObject("owner_id", UUID.class))
                            .add(rs.getString("reason"));
                });
        reasons.replaceAll((id, values) -> Set.copyOf(values));
        return Map.copyOf(reasons);
    }

    @Override
    public void deleteSignupData(UUID accountId) {
        // Cart and order history is protected, never disposable signup data.
    }
}
