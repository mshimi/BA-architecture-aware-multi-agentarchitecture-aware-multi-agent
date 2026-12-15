package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.external.PaymentsGateway;
import com.example.demo.cart.internal.external.PromocodeGateway;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recovers a payment that completed at the gateway but whose webhook was never received: for a stranded order it
 * asks the gateway whether the session was actually paid and, if so, marks it PAID through {@link
 * Order#reconcilePaid} (honouring a genuinely-paid order even after its window lapsed) and records the promo
 * redemption. Marking PAID raises {@code OrderEvent.Paid} — the {@code booking} module fulfils it from there, so
 * bookings appear <em>eventually</em>, not inside this transaction. Idempotent: an order already {@code PAID} is
 * reported {@code ALREADY_FULFILLED} without touching the gateway (a paid order whose booking creation is still
 * pending is recovered by the event registry's incomplete-publication retry, not by this reconcile). Driven per
 * order by {@link PaymentReconciliationRunner} on startup.
 */
@UseCase
public class ReconcilePaidOrderUseCase {

    private static final Logger log = LoggerFactory.getLogger(ReconcilePaidOrderUseCase.class);

    private final OrderRepository orders;
    private final PromocodeGateway promocode;
    private final PaymentsGateway payments;

    private final java.time.Clock clock;

    private final org.springframework.transaction.support.TransactionTemplate tx;

    ReconcilePaidOrderUseCase(OrderRepository orders, PromocodeGateway promocode,
            PaymentsGateway payments, java.time.Clock clock,
            org.springframework.transaction.PlatformTransactionManager txManager) {
        this.clock = clock;
        this.orders = orders;
        this.promocode = promocode;
        this.payments = payments;
        this.tx = new org.springframework.transaction.support.TransactionTemplate(txManager);
    }

    /** The result of reconciling one order. */
    public enum Outcome { RECONCILED, ALREADY_FULFILLED, NOT_PAID, SKIPPED }

    /**
     * Deliberately NOT {@code @Transactional} (A13): the gateway reconcile is a Stripe call, and it used to
     * run while this method's transaction held a pool connection. Now the gates run first (plain reads), the
     * Stripe question is asked with no transaction open, and only the settle runs inside a narrow
     * {@code TransactionTemplate} block — re-checking the status, because the webhook may have won the race
     * in between.
     */
    public Outcome reconcile(UUID orderId) {
        Order preRead = orders.findById(orderId).orElse(null);
        if (preRead == null || preRead.paymentIntentRef() == null
                || preRead.status() == OrderStatus.SUPERSEDED || preRead.status() == OrderStatus.CHECKOUT) {
            return Outcome.SKIPPED;
        }
        if (preRead.status() == OrderStatus.PAID) {
            return Outcome.ALREADY_FULFILLED; // webhook won, or a prior reconcile
        }
        return switch (payments.reconcile(preRead.paymentIntentRef())) {
            case PaymentsGateway.Paid paid -> tx.execute(status -> {
                Order order = orders.findById(orderId).orElse(null);
                if (order == null || order.status() == OrderStatus.SUPERSEDED
                        || order.status() == OrderStatus.CHECKOUT) {
                    return Outcome.SKIPPED;
                }
                if (order.status() == OrderStatus.PAID) {
                    return Outcome.ALREADY_FULFILLED; // the webhook landed between the gate and here
                }
                order.reconcilePaid(paid.fee(), clock.instant());
                orders.save(order);
                if (order.promoCodeId() != null) {
                    promocode.recordRedemption(order.promoCodeId(), order.id(), order.ownerId(),
                            order.discountTotal(), order.paymentCurrency());
                }
                log.info("Reconciled stranded paid order {} ({}) from a missed webhook — fulfilment follows the "
                        + "Paid event", order.reference(), order.id());
                return Outcome.RECONCILED;
            });
            case PaymentsGateway.NotPaid ignored -> Outcome.NOT_PAID;
        };
    }
}
