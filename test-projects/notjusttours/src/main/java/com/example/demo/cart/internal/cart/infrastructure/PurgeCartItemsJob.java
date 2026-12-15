package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.shared.cron.CronJob;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nightly sweep of {@code cart_items} — the sweeper the table never had (cart I5).
 *
 * <p>The table only ever grew: removal is a soft status flip (order lines reference the rows, so hard
 * delete on removal is not an option), expiry is a timestamp passing, and every guest visit mints fresh
 * rows under a fresh guest id. Thirty minutes after each visit the rows are garbage — and the cart badge
 * query on every storefront page still scanned them (I4's indexes fix the scan; this fixes the growth).
 *
 * <p>Deleted: rows expired for longer than the retention AND referenced by no {@code order_items} line.
 * The anti-join is the rule — an ordered row is the order's history and stays for its lifetime — and the
 * FK from {@code order_items} enforces it even if this query were wrong. The retention keeps a few days
 * of expired rows around for support ("my cart emptied itself — what did it hold?").
 */
@Component
class PurgeCartItemsJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(PurgeCartItemsJob.class);
    private static final Duration RETENTION = Duration.ofDays(3);

    private final CartItemJpaRepository items;
    private final Clock clock;

    PurgeCartItemsJob(CartItemJpaRepository items, Clock clock) {
        this.items = items;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "purge-cart-items";
    }

    // @Transactional sits HERE, on the interface-declared entry point — on an inner method it would be
    // self-invocation from run() and the proxy (and the transaction) would be silently bypassed.
    @Override
    @Transactional
    public void run() {
        int removed = items.purgeExpiredUnreferenced(clock.instant().minus(RETENTION));
        if (removed > 0) {
            log.info("Purged {} expired, unordered cart item(s)", removed);
        }
    }
}
