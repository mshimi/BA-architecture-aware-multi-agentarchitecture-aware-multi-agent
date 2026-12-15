package com.example.demo.cart.internal.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.cart.OrderEvent;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * {@link Order#reconcilePaid(Money)} — the startup-reconciliation transition that honours a genuinely-paid order
 * even after its window lapsed: {@code AWAITING_PAYMENT} / {@code EXPIRED} / {@code PAYMENT_FAILED} → {@code PAID}
 * (raising {@code OrderEvent.Paid} and storing the processor fee), a no-op on an already-{@code PAID} order (the
 * first fee wins), and rejected on a {@code SUPERSEDED} or still-{@code CHECKOUT} order.
 */
class OrderReconcileTest {

    private static final Money FEE = Money.of(new BigDecimal("2.91"), Currency.EUR);

    private static Order awaitingPayment() {
        Order order = Order.create("ORD-RC0001", UUID.randomUUID(), Currency.EUR, 30, List.of(), java.time.Instant.now());
        order.freezeForPayment(30, new BigDecimal("100.00"), "cs_reconcile", FrozenLineGross.empty(), java.time.Instant.now());
        return order;
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> events(Order order) {
        try {
            Method m = AbstractAggregateRoot.class.getDeclaredMethod("domainEvents");
            m.setAccessible(true);
            return (Collection<Object>) m.invoke(order);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void reconcilesAnAwaitingPaymentOrderAndStoresTheFee() {
        Order order = awaitingPayment();

        order.reconcilePaid(FEE, java.time.Instant.now());

        assertThat(order.status()).isEqualTo(OrderStatus.PAID);
        assertThat(order.processorFee()).isEqualTo(FEE);
        assertThat(events(order)).anySatisfy(e -> assertThat(e).isInstanceOf(OrderEvent.Paid.class));
    }

    @Test
    void reconcilesAnExpiredOrder() {
        Order order = awaitingPayment();
        order.expire();

        order.reconcilePaid(FEE, java.time.Instant.now());

        assertThat(order.status()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void reconcilesAPaymentFailedOrder() {
        Order order = awaitingPayment();
        order.markPaymentFailed();

        order.reconcilePaid(FEE, java.time.Instant.now());

        assertThat(order.status()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void isANoOpOnAnAlreadyPaidOrderAndKeepsTheFirstFee() {
        Order order = awaitingPayment();
        order.reconcilePaid(FEE, java.time.Instant.now()); // → PAID

        order.reconcilePaid(Money.of(new BigDecimal("9.99"), Currency.EUR), java.time.Instant.now()); // must not throw or overwrite

        assertThat(order.status()).isEqualTo(OrderStatus.PAID);
        assertThat(order.processorFee()).isEqualTo(FEE);
    }

    @Test
    void rejectsASupersededOrder() {
        Order order = awaitingPayment();
        order.supersede(UUID.randomUUID());

        assertThatThrownBy(() -> order.reconcilePaid(FEE, java.time.Instant.now())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsAStillCheckoutOrder() {
        Order order = Order.create("ORD-RC0002", UUID.randomUUID(), Currency.EUR, 30, List.of(), java.time.Instant.now());

        assertThatThrownBy(() -> order.reconcilePaid(FEE, java.time.Instant.now())).isInstanceOf(IllegalStateException.class);
    }
}
