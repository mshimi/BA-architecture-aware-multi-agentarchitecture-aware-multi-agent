package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.domain
        .CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.shared.cron.CronJob;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lapse goodwill whose date has passed.
 *
 * <p><strong>Only goodwill.</strong> A cancellation refund is the customer's own money coming back and never
 * expires — expiring it would be keeping what they paid us. The rule lives on {@code GrantSource}, is enforced
 * by the lot, and is backed by a database check; this job could not lapse a refund if it tried.
 *
 * <p>Recorded rather than merely filtered. Lapsing writes an {@code EXPIRE} movement and moves the lot to
 * {@code EXPIRED}, so finance can post the write-back and a customer's statement can say <em>"€40 expired on
 * 3 August"</em> instead of the money simply ceasing to appear.
 *
 * <p>The reads do not wait for it. {@code usableCreditAt} already excludes anything past its date, so a job
 * that fails to run understates nobody's balance and over-credits nobody either. It materialises what the
 * reads already know.
 */
@Component
class ExpireGoodwillJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(ExpireGoodwillJob.class);

    private final CustomerCreditAccountRepository accounts;
    private final ExpireGoodwillForCustomer expiry;
    private final Clock clock;

    ExpireGoodwillJob(CustomerCreditAccountRepository accounts, ExpireGoodwillForCustomer expiry, Clock clock) {
        this.accounts = accounts;
        this.expiry = expiry;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "expire-goodwill";
    }

    /**
     * One account per transaction, for the reason the order sweep learned: a batch transaction means one bad
     * account stops every other account being swept, every hour, indefinitely.
     */
    @Override
    public void run() {
        Instant now = clock.instant();
        List<UUID> customers = accounts.customersWithExpiredGoodwill(now);
        if (customers.isEmpty()) {
            return;
        }
        log.info("Expiring lapsed goodwill for {} customer(s)", customers.size());
        for (UUID customerId : customers) {
            try {
                expiry.expireFor(customerId, now);
            } catch (RuntimeException e) {
                log.warn("Could not expire goodwill for customer {}: {}", customerId, e.toString());
            }
        }
    }
}

/** One account's worth of expiry, in its own transaction — a separate bean so the proxy applies. */
@Component
class ExpireGoodwillForCustomer {

    private final CustomerCreditAccountRepository accounts;

    ExpireGoodwillForCustomer(CustomerCreditAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional
    void expireFor(UUID customerId, Instant now) {
        accounts.findByCustomerId(customerId).ifPresent(account -> {
            account.expireLotsAt(now, null);
            accounts.save(account);
        });
    }
}
