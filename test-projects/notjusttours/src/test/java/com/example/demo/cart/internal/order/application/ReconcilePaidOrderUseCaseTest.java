package com.example.demo.cart.internal.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.external.PaymentsGateway;
import com.example.demo.cart.internal.external.PromocodeGateway;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link ReconcilePaidOrderUseCase} orchestration: a stranded order the gateway confirms was paid is marked PAID
 * (fulfilment follows the raised {@code OrderEvent.Paid} asynchronously) and its promo recorded; an already-PAID
 * order, an unpaid session, and a superseded order are each handled without touching the domain transition. The
 * gateway + repository are mocked — the domain transition and the booking-side fulfilment are covered by their
 * own tests.
 */
class ReconcilePaidOrderUseCaseTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final PromocodeGateway promocode = mock(PromocodeGateway.class);
    private final PaymentsGateway payments = mock(PaymentsGateway.class);
    private final ReconcilePaidOrderUseCase useCase = new ReconcilePaidOrderUseCase(orders, promocode, payments,
            java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC), NoOpTransactions.manager());

    private static final java.time.Instant NOW = java.time.Instant.parse("2026-08-01T10:00:00Z");

    private final UUID orderId = UUID.randomUUID();
    private final UUID promoId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private final BigDecimal discountTotal = new BigDecimal("9.00");
    private final Money fee = Money.of(new BigDecimal("2.91"), Currency.EUR);
    private Order order;

    @BeforeEach
    void setUp() {
        order = mock(Order.class);
        when(order.id()).thenReturn(orderId);
        when(order.reference()).thenReturn("ORD-RC1");
        when(order.paymentIntentRef()).thenReturn("cs_1");
        when(order.status()).thenReturn(OrderStatus.EXPIRED);
        when(order.promoCodeId()).thenReturn(promoId);
        when(order.ownerId()).thenReturn(ownerId);
        when(order.discountTotal()).thenReturn(discountTotal);
        when(order.paymentCurrency()).thenReturn(Currency.EUR);
        when(orders.findById(orderId)).thenReturn(Optional.of(order));
    }

    @Test
    void reconcilesAPaidStrandedOrderAndRecordsThePromo() {
        when(payments.reconcile("cs_1")).thenReturn(new PaymentsGateway.Paid(fee));

        assertThat(useCase.reconcile(orderId)).isEqualTo(ReconcilePaidOrderUseCase.Outcome.RECONCILED);

        verify(order).reconcilePaid(fee, NOW);
        verify(orders).save(order);
        // With who booked it and what it saved them — without these the attribution report can only count
        // rows, and a reconciled order would be the one redemption it could say nothing about.
        verify(promocode).recordRedemption(promoId, orderId, ownerId, discountTotal, Currency.EUR);
    }

    @Test
    void reportsAnAlreadyPaidOrderWithoutHittingTheGateway() {
        when(order.status()).thenReturn(OrderStatus.PAID);

        assertThat(useCase.reconcile(orderId)).isEqualTo(ReconcilePaidOrderUseCase.Outcome.ALREADY_FULFILLED);

        verify(order, never()).reconcilePaid(any(), any());
        verifyNoInteractions(payments);
    }

    @Test
    void doesNotMarkPaidWhenTheSessionWasNotPaid() {
        when(payments.reconcile("cs_1")).thenReturn(new PaymentsGateway.NotPaid());

        assertThat(useCase.reconcile(orderId)).isEqualTo(ReconcilePaidOrderUseCase.Outcome.NOT_PAID);

        verify(order, never()).reconcilePaid(any(), any());
        verify(orders, never()).save(any());
    }

    @Test
    void skipsASupersededOrderWithoutHittingTheGateway() {
        when(order.status()).thenReturn(OrderStatus.SUPERSEDED);

        assertThat(useCase.reconcile(orderId)).isEqualTo(ReconcilePaidOrderUseCase.Outcome.SKIPPED);

        verifyNoInteractions(payments);
        verify(order, never()).reconcilePaid(any(), any());
    }
}
