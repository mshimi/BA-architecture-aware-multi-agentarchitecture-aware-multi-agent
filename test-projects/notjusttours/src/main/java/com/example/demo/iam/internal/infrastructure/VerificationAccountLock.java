package com.example.demo.iam.internal.infrastructure;

import jakarta.persistence.EntityManager;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class VerificationAccountLock {

    private final JdbcTemplate jdbc;
    private final EntityManager entities;

    public VerificationAccountLock(JdbcTemplate jdbc, EntityManager entities) {
        this.jdbc = jdbc;
        this.entities = entities;
    }

    public Optional<UUID> lockPendingById(UUID accountId, String email) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(email, "email");
        return lock("""
                select id from users
                where id = ? and email = ? and state = 'PENDING_VERIFICATION'
                for update
                """, accountId, email);
    }

    public Optional<UUID> lockPendingByEmail(String email) {
        Objects.requireNonNull(email, "email");
        return lock("""
                select id from users
                where email = ? and state = 'PENDING_VERIFICATION'
                for update
                """, email);
    }

    private Optional<UUID> lock(String sql, Object... arguments) {
        // JDBC must see accounts registered through JPA in this same transaction.
        entities.flush();
        return jdbc.query(sql, (rs, index) -> rs.getObject("id", UUID.class), arguments)
                .stream().findFirst();
    }
}
