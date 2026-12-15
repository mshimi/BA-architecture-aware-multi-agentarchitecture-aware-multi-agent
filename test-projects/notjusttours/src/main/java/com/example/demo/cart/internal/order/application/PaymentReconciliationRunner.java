package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * On startup, recovers payments that completed at Stripe but whose webhook was never received (app down / endpoint
 * error during the pay window) — otherwise the customer paid but got nothing and the order was expired by
 * {@link ExpireStaleOrdersJob}. Loads the stranded orders ({@link OrderRepository#findStranded()}) and runs each
 * through {@link ReconcilePaidOrderUseCase} in its own transaction, best-effort: one order's failure never aborts the
 * sweep. Mirrors the startup-hook idiom of {@code FaqSeeder} and the recover-after-restart shape of
 * {@code StagedUploadRecoveryJob}.
 */
@Component
class PaymentReconciliationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciliationRunner.class);

    private final OrderRepository orders;
    private final ReconcilePaidOrderUseCase reconcile;

    PaymentReconciliationRunner(OrderRepository orders, ReconcilePaidOrderUseCase reconcile) {
        this.orders = orders;
        this.reconcile = reconcile;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<Order> stranded = orders.findStranded();
        if (stranded.isEmpty()) {
            return;
        }
        int reconciled = 0;
        for (Order order : stranded) {
            try {
                if (reconcile.reconcile(order.id()) == ReconcilePaidOrderUseCase.Outcome.RECONCILED) {
                    reconciled++;
                }
            } catch (RuntimeException e) {
                // Best-effort: keep sweeping the rest even if one order's reconciliation fails.
                log.warn("Reconciliation of stranded order {} failed: {}", order.id(), e.getMessage());
            }
        }
        log.info("Payment reconciliation on startup: {} of {} stranded order(s) were paid and fulfilled",
                reconciled, stranded.size());
    }
}
