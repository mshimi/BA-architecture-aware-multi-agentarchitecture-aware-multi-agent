package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.iam.internal.application.cleanup.CleanupSelectionLifecycle;
import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class CleanupConfirmationRollbackTest {

    @Autowired CleanupSelectionRepository selections;
    @Autowired CleanupSelectionAudit audit;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;

    @Test
    void auditFailureRollsBackConfirmationAndAuditTogether() {
        UUID actor = UUID.randomUUID();
        UUID selection = UUID.randomUUID();
        var transaction = new TransactionTemplate(transactions);
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        transaction.executeWithoutResult(status -> selections.create(
                selection, actor, new CleanupWindow(now.minusSeconds(60), 168, 24),
                now, List.of(UUID.randomUUID())));

        var failure = new IllegalStateException("Audit write failed");
        CleanupSelectionAudit failingAudit = confirmation -> {
            audit.confirmed(confirmation);
            throw failure;
        };
        var lifecycle = new CleanupSelectionLifecycle(selections, failingAudit, clock);
        try {
            assertThatThrownBy(() -> transaction.executeWithoutResult(
                    status -> lifecycle.confirm(actor, selection, "DELETE")))
                    .isSameAs(failure);
            assertThat(jdbc.queryForObject("""
                    select status = 'PREPARED' and confirmed_at is null
                    from customer_cleanup_selections where id = ?
                    """, Boolean.class, selection)).isTrue();
            assertThat(jdbc.queryForObject("""
                    select count(*) from audit_entries
                    where action = 'CUSTOMER_CLEANUP_CONFIRMED' and target_id = ?
                    """, Long.class, selection.toString())).isZero();
        } finally {
            jdbc.update("delete from customer_cleanup_selections where id = ?", selection);
        }
    }
}
