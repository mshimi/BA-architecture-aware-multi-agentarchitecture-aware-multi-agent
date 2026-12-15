package com.example.demo.security.internal.config;

import com.example.demo.shared.cron.CronJob;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Daily Cloud Scheduler housekeeping. Rate-limit expiry is checked on requests
 * and does not depend on this job running.
 */
@Component
class RateLimitCleanupJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(RateLimitCleanupJob.class);
    private static final int MAX_BATCHES = 100;
    private static final long MAX_RUN_NANOS = Duration.ofSeconds(60).toNanos();

    private final SharedRateLimiter limiter;

    RateLimitCleanupJob(SharedRateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public String name() {
        return "rate-limit-cleanup";
    }

    @Override
    public void run() {
        long started = System.nanoTime();
        int total = 0;
        for (int batch = 0; batch < MAX_BATCHES
                && System.nanoTime() - started < MAX_RUN_NANOS; batch++) {
            int removed = limiter.removeExpiredCounters();
            total += removed;
            if (removed < 10_000) {
                log.info("Rate-limit cleanup removed {} expired counters", total);
                return;
            }
        }
        log.warn("Rate-limit cleanup stopped at its run limit after removing {} counters", total);
    }
}
