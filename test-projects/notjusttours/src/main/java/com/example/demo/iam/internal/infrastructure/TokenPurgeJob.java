package com.example.demo.iam.internal.infrastructure;

import com.example.demo.shared.cron.CronJob;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nightly sweep of the {@code tokens} table — consumed verification/reset links and long-expired ones.
 *
 * <p>They accumulated forever (I: "tokens never purged"): every registration and every forgotten-password
 * click a row, none of which can ever validate again once consumed or expired. The seven-day grace on
 * expiry keeps recent rows around for support questions ("the link says invalid — when did it expire?");
 * consumed rows go at once, because {@code consumedAt} already told their story.
 *
 * <p>Raw token values never sit in these rows (only hashes), so this is hygiene, not a leak fix — the
 * related finding about raw tokens in {@code event_publication} is the event registry's, not this table's.
 */
@Component
class TokenPurgeJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(TokenPurgeJob.class);
    private static final Duration EXPIRY_GRACE = Duration.ofDays(7);

    private final TokenJpaRepository tokens;
    private final Clock clock;

    TokenPurgeJob(TokenJpaRepository tokens, Clock clock) {
        this.tokens = tokens;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "token-purge";
    }

    // @Transactional sits on the interface-declared entry point — on an inner method it would be
    // self-invocation and the transaction would be silently bypassed.
    @Override
    @Transactional
    public void run() {
        int removed = tokens.deleteSpent(clock.instant().minus(EXPIRY_GRACE));
        if (removed > 0) {
            log.info("Purged {} spent auth token(s)", removed);
        }
    }
}
