package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.iam.VerifyEmailUseCase.Command;
import com.example.demo.iam.VerifyEmailUseCase.IssueForRegistration;
import com.example.demo.iam.VerifyEmailUseCase.Resend;
import com.example.demo.iam.internal.infrastructure.VerificationAccountLock;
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
class RegistrationVerificationCleanupTest {

    @Autowired VerifyEmailUseCase verifyEmail;
    @Autowired VerificationAccountLock accountLocks;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void registrationIssuesForTheOriginalAccountAndKeepsTheCooldown() {
        Email email = email();
        UUID id = seed(email, "PENDING_VERIFICATION");
        var command = new IssueForRegistration(id, email);

        assertThat(verifyEmail.execute(command).isSuccess()).isTrue();
        assertThat(verifyEmail.execute(command).isSuccess()).isTrue();
        entities.flush();
        assertThat(tokenCount(id)).isEqualTo(1);
    }

    @Test
    void staleRegistrationCannotIssueForAReplacementAccountWithTheSameEmail() {
        Email email = email();
        UUID original = seed(email, "PENDING_VERIFICATION");
        jdbc.update("delete from users where id = ?", original);
        UUID replacement = seed(email, "PENDING_VERIFICATION");

        assertThat(verifyEmail.execute(
                new IssueForRegistration(original, email)).isSuccess()).isTrue();
        entities.flush();
        assertThat(tokenCount(original)).isZero();
        assertThat(tokenCount(replacement)).isZero();
    }

    @Test
    void registrationWithAnOutdatedEmailDoesNotIssueAToken() {
        UUID id = seed(email(), "PENDING_VERIFICATION");

        assertThat(verifyEmail.execute(
                new IssueForRegistration(id, email())).isSuccess()).isTrue();
        entities.flush();
        assertThat(tokenCount(id)).isZero();
    }

    @Test
    void nonPendingAccountsDoNotReceiveRegistrationTokens() {
        for (String state : List.of("ACTIVE", "SUSPENDED", "DEACTIVATED", "DELETED")) {
            Email email = email();
            UUID id = seed(email, state);
            assertThat(verifyEmail.execute(
                    new IssueForRegistration(id, email)).isSuccess()).isTrue();
            entities.flush();
            assertThat(tokenCount(id)).isZero();
        }
    }

    @Test
    void ordinaryResendsKeepTheirCooldownAndGenericSuccessResponse() {
        Email email = email();
        UUID id = seed(email, "PENDING_VERIFICATION");

        assertThat(verifyEmail.execute(new Resend(email)).isSuccess()).isTrue();
        assertThat(verifyEmail.execute(new Resend(email)).isSuccess()).isTrue();
        assertThat(verifyEmail.execute(new Resend(email())).isSuccess()).isTrue();
        entities.flush();
        assertThat(tokenCount(id)).isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void accountLocksRequireTheIssuanceTransaction() {
        assertThatThrownBy(() -> accountLocks.lockPendingByEmail(email().value()))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> accountLocks.lockPendingById(
                UUID.randomUUID(), email().value()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void deletionBlocksBothIssuancePathsAndRetriesCannotRecreateTokens() {
        Email email = email();
        UUID id = seed(email, "PENDING_VERIFICATION");
        List<Command> commands = List.of(
                new IssueForRegistration(id, email), new Resend(email));
        var transaction = new TransactionTemplate(transactions);

        try (var executor = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(status -> {
                jdbc.update("delete from users where id = ?", id);
                for (Command command : commands) {
                    var attempt = executor.submit(() ->
                            transaction.executeWithoutResult(ignored -> {
                                jdbc.execute("set local lock_timeout = '500ms'");
                                verifyEmail.execute(command);
                            }));
                    assertThatThrownBy(() -> attempt.get(5, TimeUnit.SECONDS))
                            .isInstanceOf(ExecutionException.class)
                            .rootCause()
                            .isInstanceOfSatisfying(SQLException.class,
                                    cause -> assertThat(cause.getSQLState()).isEqualTo("55P03"));
                }
            });

            for (Command command : commands) {
                assertThat(verifyEmail.execute(command).isSuccess()).isTrue();
            }
            assertThat(tokenCount(id)).isZero();
            assertThat(jdbc.queryForObject(
                    "select count(*) from users where id = ?", Long.class, id)).isZero();
        } finally {
            jdbc.update("delete from tokens where user_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    private Email email() {
        return new Email(UUID.randomUUID() + "@example.invalid");
    }

    private UUID seed(Email email, String state) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Verification test', 0, 'CUSTOMER', 'EMAIL', ?, 0)
                """, id, email.value(), state);
        return id;
    }

    private long tokenCount(UUID id) {
        return jdbc.queryForObject("""
                select count(*) from tokens
                where user_id = ? and type = 'EMAIL_VERIFICATION'
                """, Long.class, id);
    }
}
