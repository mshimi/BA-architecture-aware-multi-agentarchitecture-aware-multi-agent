package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.shared.cron.CronJob;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The approaching-deadline reminder (on-request §6.5): a submitted request the supplier has not answered
 * with less than {@code app.cart.request-reminder-hours} left raises
 * {@code OrderEvent.ConfirmationDeadlineApproaching} — once, ever — so ops re-pings the supplier before the
 * window closes on a customer who was promised an answer. Triggered every 15 minutes by the
 * {@code remind-approaching-deadlines} cron.
 *
 * <p>Work-list shape of {@code ExpireStaleOrdersJob}: the sweep itself is not transactional, each order is
 * reminded in its own transaction, and idempotency lives in the aggregate — the marker is stamped in the
 * same transaction that raises the event, so a re-scan (or a crash between orders) can never remind twice.
 */
@Component
class RemindApproachingDeadlinesJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(RemindApproachingDeadlinesJob.class);

    private final OrderRepository orders;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final Duration reminderWindow;

    RemindApproachingDeadlinesJob(OrderRepository orders, PlatformTransactionManager txManager, Clock clock,
            @Value("${app.cart.request-reminder-hours:6}") long reminderHours) {
        this.orders = orders;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
        this.reminderWindow = Duration.ofHours(reminderHours);
    }

    @Override
    public String name() {
        return "remind-approaching-deadlines";
    }

    @Override
    public void run() {
        for (Order order : orders.findDeadlineApproaching(clock.instant().plus(reminderWindow))) {
            try {
                remind(order.id());
            } catch (RuntimeException e) {
                log.warn("Could not remind order {}: {}", order.id(), e.toString());
            }
        }
    }

    /** One order, one transaction — a reload inside it, so a race with the answer is settled by the guard. */
    private void remind(UUID orderId) {
        tx.executeWithoutResult(status -> orders.findById(orderId).ifPresent(order -> {
            order.remindDeadlineApproaching(clock.instant());
            orders.save(order);
        }));
    }
}
