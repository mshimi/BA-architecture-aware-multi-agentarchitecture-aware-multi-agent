package com.example.demo.shared.infrastructure;

import com.example.demo.shared.cron.CronJob;
import java.time.Duration;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.stereotype.Component;

/**
 * Puts failed event publications back through their listeners.
 *
 * <p><strong>Without this, an async listener that throws loses its event forever.</strong> That is not the
 * behaviour the code assumed: half a dozen javadocs across this codebase argue that a handler may fail
 * because "the event is written to {@code event_publication} before this runs, so it is retried rather than
 * lost". Spring Modulith records the row, but it resubmits nothing on its own —
 * {@code republish-outstanding-events-on-restart} defaults to {@code false}, and the staleness monitor only
 * marks in-flight rows failed. The registry was a record of what had been dropped.
 *
 * <h2>Why it matters more than "a handler occasionally fails"</h2>
 *
 * The aggregates are built to lose races on purpose. {@code CustomerCreditAccount} carries an
 * {@code @Version} so two checkouts cannot both spend the same last €10, and one account per customer is a
 * unique constraint. Both are correct — and both work by making one of the two transactions <em>fail</em>.
 *
 * <p>Which is fine when the loser retries and fatal when it does not. Cancelling a two-ride transfer publishes
 * one {@code CustomerOwedMoney} per ride; the handlers run concurrently, one hits the optimistic lock, and
 * without a retry that ride's refund is simply gone — the booking cancelled, the customer owed money, and
 * nothing anywhere recording it. Optimistic locking without redelivery is not concurrency control, it is a
 * coin toss.
 *
 * <h2>Why a minimum age</h2>
 *
 * A publication is only picked up once it has been failing for a while. A handler that is mid-flight has not
 * failed, and resubmitting under it would run the same listener twice concurrently — the exact contention the
 * retry exists to resolve. The idempotency keys would hold, but making them do that work every minute is
 * asking a safety net to be a mechanism.
 *
 * <h2>Triggered over HTTP, and paired with the staleness monitor</h2>
 *
 * Since 2026-08 this runs as the {@code events-retry} Cloud Scheduler cron (every minute), not an in-JVM
 * {@code @Scheduled} loop. Under CPU throttling a listener can also be <em>starved</em> rather than fail —
 * the row then sits PROCESSING (or RESUBMITTED, where it eats {@code maxInFlight} headroom) and this class
 * cannot see it: {@code FailedEventPublications} reads FAILED rows only. The
 * {@code spring.modulith.events.staleness.*} properties are what tip those rows to FAILED after 30 minutes,
 * putting them back in reach of this retry. The two are one mechanism; do not remove either half.
 */
@Component
class EventPublicationRetry implements CronJob {

    /** Long enough that anything still running is running, short enough that a lost refund is minutes old. */
    private static final Duration MIN_AGE = Duration.ofMinutes(2);

    /** A bound, so a bad deploy that failed thousands of events does not resubmit them all at once. */
    private static final int BATCH = 50;
    private static final int IN_FLIGHT = 10;

    private final FailedEventPublications failed;

    EventPublicationRetry(FailedEventPublications failed) {
        this.failed = failed;
    }

    @Override
    public String name() {
        return "events-retry";
    }

    /**
     * Not transactional, and it must not be: each resubmitted publication runs its listener in its own
     * transaction, which is the whole point. A batch transaction here would mean one poisonous event blocking
     * every other one, every minute, forever — the shape the order-expiry sweep already learned to avoid.
     *
     * <p>No catch, deliberately (unlike the {@code @Scheduled} era, which had to keep its thread alive):
     * a failure now surfaces as the dispatcher's 500, and Cloud Scheduler records the failed run.
     */
    @Override
    public void run() {
        failed.resubmit(ResubmissionOptions.defaults()
                .withMinAge(MIN_AGE)
                .withBatchSize(BATCH)
                .withMaxInFlight(IN_FLIGHT));
    }
}
