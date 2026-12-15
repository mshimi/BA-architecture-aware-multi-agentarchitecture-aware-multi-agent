package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.CustomerRegistrationGuard;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class CustomerRegistrationGuardAdapter implements CustomerRegistrationGuard {

    private final JdbcTemplate jdbc;

    CustomerRegistrationGuardAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockExistingCustomer(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return jdbc.query("""
                select role, state from users
                where id = ?
                for update
                """, (rs, index) ->
                "CUSTOMER".equals(rs.getString("role"))
                        && !"DELETED".equals(rs.getString("state")), accountId)
                .stream().findFirst().orElse(false);
    }
}
