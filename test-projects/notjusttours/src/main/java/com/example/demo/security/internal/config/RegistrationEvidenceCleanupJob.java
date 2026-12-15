package com.example.demo.security.internal.config;

import com.example.demo.shared.cron.CronJob;
import com.example.demo.iam.CleanupSelectionRetention;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class RegistrationEvidenceCleanupJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(RegistrationEvidenceCleanupJob.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final CleanupSelectionRetention selections;

    RegistrationEvidenceCleanupJob(JdbcTemplate jdbc, PlatformTransactionManager manager,
            @Lazy CleanupSelectionRetention selections) {
        this.jdbc = jdbc;
        this.selections = selections;
        this.transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transactions.setTimeout(3);
    }

    @Override
    public String name() {
        return "registration-evidence-cleanup";
    }

    @Override
    public void run() {
        long started = System.nanoTime();
        for (int batch = 0; batch < 100
                && System.nanoTime() - started < Duration.ofSeconds(60).toNanos(); batch++) {
            Integer removed = transactions.execute(status -> {
                int details = jdbc.update("""
                        delete from registration_attempt_details
                        where attempt_id in (
                            select attempt_id from registration_attempt_details
                            where captured_at <= statement_timestamp() - interval '7 days'
                            order by captured_at limit 10000
                            for update skip locked
                        )
                        """);
                int attempts = jdbc.update("""
                        delete from registration_attempts
                        where id in (
                            select id from registration_attempts
                            where occurred_at <= statement_timestamp() - interval '90 days'
                            order by occurred_at limit 10000
                            for update skip locked
                        )
                        """);
                return details + attempts;
            });
            int removedSelections = selections.removeExpiredBatch();
            if ((removed == null || removed == 0) && removedSelections == 0) return;
        }
        log.warn("Registration evidence/selection cleanup reached its run limit; more rows may remain");
    }
}
