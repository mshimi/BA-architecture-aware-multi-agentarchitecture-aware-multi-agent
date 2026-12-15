package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.shared.cron.CronJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Bookkeeping sweep that stamps orders whose validity window has elapsed as EXPIRED and cancels any live payment
 * session they held (so an abandoned tab can no longer pay). Correctness does not depend on it — validity is
 * enforced lazily on every access ({@code Order.isValid()}) — but the sweep frees items back to the cart promptly
 * and raises the {@code OrderEvent.Expired} events. Triggered every minute by the {@code expire-stale-orders}
 * Cloud Scheduler cron.
 */
@Component
class ExpireStaleOrdersJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(ExpireStaleOrdersJob.class);

    private final OrderRepository orders;
    private final ExpireStaleOrder expiry;

    ExpireStaleOrdersJob(OrderRepository orders, ExpireStaleOrder expiry) {
        this.orders = orders;
        this.expiry = expiry;
    }

    @Override
    public String name() {
        return "expire-stale-orders";
    }

    /**
     * Find what has gone stale, and expire each one on its own.
     *
     * <p><strong>Deliberately not transactional.</strong> Its job is to produce a work list; each item is
     * then its own transaction. This used to be one transaction for the whole batch, so anything that failed
     * on a single order rolled back every other order in the tick — and the next tick found the same batch
     * and failed the same way, indefinitely.
     */
    @Override
    public void run() {
        for (Order order : orders.findExpired()) {
            try {
                expiry.expire(order.id());
            } catch (RuntimeException e) {
                log.warn("Could not expire order {}: {}", order.id(), e.toString());
            }
        }
    }
}
