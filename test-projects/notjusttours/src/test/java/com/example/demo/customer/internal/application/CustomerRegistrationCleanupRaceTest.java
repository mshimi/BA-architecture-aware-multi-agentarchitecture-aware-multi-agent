package com.example.demo.customer.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.iam.CustomerRegistrationGuard;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Transactional
class CustomerRegistrationCleanupRaceTest {

    @Autowired CustomerProfileRepository profiles;
    @Autowired CustomerRegistrationGuard guard;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired EntityManager entities;

    @Test
    void provisionsExistingCustomersAndIgnoresDuplicateEvents() {
        for (String state : List.of("PENDING_VERIFICATION", "ACTIVE")) {
            UUID id = seed("CUSTOMER", state);
            listener().on(event(id));
            listener().on(event(id));
            entities.flush();
            assertThat(profiles.findById(id)).isPresent();
            assertThat(profileCount(id)).isEqualTo(1);
        }
    }

    @Test
    void doesNotRecreateProfilesForMissingOrDeletedAccounts() {
        UUID missing = UUID.randomUUID();
        UUID deleted = seed("CUSTOMER", "DELETED");
        for (UUID id : List.of(missing, deleted)) {
            listener().on(event(id));
            assertThat(profileCount(id)).isZero();
        }
    }

    @Test
    void rejectsAnOldCustomerEventAfterTheAccountRoleChanged() {
        UUID id = seed("ADMIN", "ACTIVE");
        listener().on(event(id));
        assertThat(profileCount(id)).isZero();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void guardRequiresTheProvisioningTransaction() {
        assertThatThrownBy(() -> guard.lockExistingCustomer(UUID.randomUUID()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void deletionBlocksProvisioningAndReplayAfterCommitDoesNotRecreateTheProfile() {
        var transaction = new TransactionTemplate(transactions);
        UUID id = transaction.execute(status -> {
            UUID account = seed("CUSTOMER", "PENDING_VERIFICATION");
            jdbc.update("""
                    insert into customer_profiles (user_id, created_at, version)
                    values (?, current_timestamp, 0)
                    """, account);
            return account;
        });

        try (var executor = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(status -> {
                jdbc.update("delete from users where id = ?", id);
                jdbc.update("delete from customer_profiles where user_id = ?", id);

                var replay = executor.submit(() -> transaction.executeWithoutResult(ignored -> {
                    jdbc.execute("set local lock_timeout = '500ms'");
                    listener().on(event(id));
                }));
                assertThatThrownBy(() -> replay.get(5, TimeUnit.SECONDS))
                        .isInstanceOf(ExecutionException.class)
                        .rootCause()
                        .isInstanceOfSatisfying(SQLException.class,
                                cause -> assertThat(cause.getSQLState()).isEqualTo("55P03"));
            });

            transaction.executeWithoutResult(status -> listener().on(event(id)));
            assertThat(profileCount(id)).isZero();
            assertThat(jdbc.queryForObject(
                    "select count(*) from users where id = ?", Long.class, id)).isZero();
        } finally {
            jdbc.update("delete from customer_profiles where user_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    private CustomerRegistrationListener listener() {
        // Invoke synchronously inside the test transaction to control the database race.
        return new CustomerRegistrationListener(profiles, guard);
    }

    private IamEvent.UserRegistered event(UUID id) {
        return new IamEvent.UserRegistered(
                id, new Email(id + "@example.invalid"), Role.CUSTOMER, true);
    }

    private UUID seed(String role, String state) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Registration test', 0, ?, 'EMAIL', ?, 0)
                """, id, id + "@example.invalid", role, state);
        return id;
    }

    private long profileCount(UUID id) {
        return jdbc.queryForObject(
                "select count(*) from customer_profiles where user_id = ?", Long.class, id);
    }
}
