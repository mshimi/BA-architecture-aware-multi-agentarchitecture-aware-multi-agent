package com.example.demo.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.payment.PaymentGateway;
import com.example.demo.payment.PaymentGateway.CheckoutSession;
import com.example.demo.payment.PaymentGateway.Failure;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.service.CheckoutService;
import com.stripe.service.checkout.SessionService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Unit-tests {@link StripePaymentGateway} against a mocked Stripe SDK: an embedded session is opened with the
 * amount in minor units and the transaction is recorded; a non-positive amount is rejected without a Stripe call;
 * a Stripe error maps to {@link Failure#GATEWAY_ERROR}.
 */
class StripePaymentGatewayTest {

    private SessionService sessions;
    private PaymentTransactionRepository transactions;
    private StripeSettlementReader settlementReader;
    private ApplicationEventPublisher events;
    private StripePaymentGateway gateway;

    @BeforeEach
    void setUp() {
        StripeClient stripe = mock(StripeClient.class);
        CheckoutService checkout = mock(CheckoutService.class);
        sessions = mock(SessionService.class);
        when(stripe.checkout()).thenReturn(checkout);
        when(checkout.sessions()).thenReturn(sessions);
        transactions = mock(PaymentTransactionRepository.class);
        settlementReader = mock(StripeSettlementReader.class);
        events = mock(ApplicationEventPublisher.class);
        gateway = new StripePaymentGateway(stripe, transactions, mock(PaymentRefundRepository.class), settlementReader, events, NoOpTransactions.manager());
    }

    private static PaymentGateway.Request request(Money amount) {
        return new PaymentGateway.Request(UUID.randomUUID(), "ORD-ABC123", amount, "buyer@example.com",
                Instant.now().plus(30, ChronoUnit.MINUTES),
                "https://front.example/checkout/return?order=ORD-ABC123",
                "https://front.example/checkout?order=ORD-ABC123",
                List.of(new PaymentGateway.Request.Line("nile-sunset-cruise", amount)));
    }

    @Test
    void opensAnEmbeddedSessionInMinorUnitsAndRecordsTheTransaction() throws StripeException {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn("cs_test_1");
        when(session.getClientSecret()).thenReturn("cs_test_1_secret_xyz");
        when(sessions.create(any(SessionCreateParams.class), any(RequestOptions.class))).thenReturn(session);

        Result<CheckoutSession, Failure> result =
                gateway.createCheckoutSession(request(Money.of(new BigDecimal("90.00"), Currency.EUR)));

        CheckoutSession opened = result.getSuccess().orElseThrow();
        assertThat(opened.sessionId()).isEqualTo("cs_test_1");
        assertThat(opened.clientSecret()).isEqualTo("cs_test_1_secret_xyz");

        ArgumentCaptor<SessionCreateParams> params = ArgumentCaptor.forClass(SessionCreateParams.class);
        verify(sessions).create(params.capture(), any(RequestOptions.class));
        SessionCreateParams sent = params.getValue();
        assertThat(sent.getUiMode()).isEqualTo(SessionCreateParams.UiMode.EMBEDDED_PAGE);
        assertThat(sent.getReturnUrl()).contains("session_id={CHECKOUT_SESSION_ID}");
        SessionCreateParams.LineItem.PriceData priceData = sent.getLineItems().get(0).getPriceData();
        assertThat(priceData.getUnitAmount()).isEqualTo(9000L); // 90.00 EUR → 9000 cents
        assertThat(priceData.getCurrency()).isEqualTo("eur");

        verify(transactions).save(any(PaymentTransaction.class));
    }

    @Test
    void theIdempotencyKeyCarriesTheAmountSoAnEditedOrderIsNotWedged() throws StripeException {
        // A bare per-order key lives ~24h at Stripe: succeed there, roll back locally, let the customer
        // edit the order, and the retry used to send the same key with different params — refused as an
        // idempotency_error until the key expired. The amount in the key means an identical retry still
        // dedupes while a changed order gets a fresh key.
        Session session = mock(Session.class);
        when(session.getId()).thenReturn("cs_test_1");
        when(session.getClientSecret()).thenReturn("secret");
        when(sessions.create(any(SessionCreateParams.class), any(RequestOptions.class))).thenReturn(session);
        UUID orderId = UUID.randomUUID();
        java.util.function.Function<String, PaymentGateway.Request> forAmount = amount ->
                new PaymentGateway.Request(orderId, "ORD-ABC123",
                        Money.of(new BigDecimal(amount), Currency.EUR), "buyer@example.com",
                        Instant.now().plus(30, ChronoUnit.MINUTES), "https://front.example/r",
                        "https://front.example/c", List.of());

        gateway.createCheckoutSession(forAmount.apply("90.00"));
        gateway.createCheckoutSession(forAmount.apply("90.00"));   // identical retry — same key
        gateway.createCheckoutSession(forAmount.apply("75.50"));   // edited order — fresh key

        ArgumentCaptor<RequestOptions> options = ArgumentCaptor.forClass(RequestOptions.class);
        verify(sessions, org.mockito.Mockito.times(3)).create(any(SessionCreateParams.class), options.capture());
        List<String> keys = options.getAllValues().stream().map(RequestOptions::getIdempotencyKey).toList();
        assertThat(keys.get(0)).isEqualTo("checkout-session:" + orderId + ":9000");
        assertThat(keys.get(1)).isEqualTo(keys.get(0));
        assertThat(keys.get(2)).isEqualTo("checkout-session:" + orderId + ":7550");
    }

    @Test
    void aReplayedCancelledSessionIsLeftBehindAndAFreshOneOpened() throws StripeException {
        // A refused freeze cancels its session (so does the payUntil sweep) — but Stripe's idempotency cache
        // keeps replaying the ORIGINAL create response for the same order+amount, a dead session the customer
        // can never pay (and whose re-saved id would collide with the unique session_id). The gateway detects
        // the replay locally — the id is already recorded, and not PENDING — and re-creates under a key
        // extended by the dead session's id, so identical retries still dedupe onto the recovery session.
        Session dead = mock(Session.class);
        when(dead.getId()).thenReturn("cs_dead");
        Session fresh = mock(Session.class);
        when(fresh.getId()).thenReturn("cs_fresh");
        when(fresh.getClientSecret()).thenReturn("cs_fresh_secret");
        when(sessions.create(any(SessionCreateParams.class), any(RequestOptions.class)))
                .thenReturn(dead, fresh);
        PaymentTransaction cancelled = mock(PaymentTransaction.class);
        when(cancelled.status()).thenReturn(PaymentTransaction.Status.CANCELLED);
        when(transactions.findBySessionId("cs_dead")).thenReturn(java.util.Optional.of(cancelled));

        Result<CheckoutSession, Failure> result =
                gateway.createCheckoutSession(request(Money.of(new BigDecimal("26.58"), Currency.EUR)));

        assertThat(result.getSuccess().orElseThrow().sessionId()).isEqualTo("cs_fresh");
        ArgumentCaptor<RequestOptions> options = ArgumentCaptor.forClass(RequestOptions.class);
        verify(sessions, org.mockito.Mockito.times(2)).create(any(SessionCreateParams.class), options.capture());
        assertThat(options.getAllValues().get(1).getIdempotencyKey())
                .isEqualTo(options.getAllValues().get(0).getIdempotencyKey() + ":after-cs_dead");
        // Only the fresh session is recorded — re-saving the dead one is exactly the crash this prevents.
        verify(transactions).save(any(PaymentTransaction.class));
    }

    @Test
    void rejectsANonPositiveAmountWithoutCallingStripe() throws StripeException {
        Result<CheckoutSession, Failure> result = gateway.createCheckoutSession(request(Money.zero(Currency.EUR)));

        assertThat(result.<Failure>fold(ok -> null, fail -> fail)).isEqualTo(Failure.INVALID_AMOUNT);
        verify(sessions, never()).create(any(SessionCreateParams.class), any(RequestOptions.class));
        verify(transactions, never()).save(any());
    }

    @Test
    void mapsAStripeErrorToGatewayError() throws StripeException {
        when(sessions.create(any(SessionCreateParams.class), any(RequestOptions.class)))
                .thenThrow(mock(StripeException.class));

        Result<CheckoutSession, Failure> result =
                gateway.createCheckoutSession(request(Money.of(new BigDecimal("10.00"), Currency.USD)));

        assertThat(result.<Failure>fold(ok -> null, fail -> fail)).isEqualTo(Failure.GATEWAY_ERROR);
        verify(transactions, never()).save(any());
    }

    @Test
    void returnsTheClientSecretOfAnOpenSessionForReMount() throws StripeException {
        Session session = mock(Session.class);
        when(session.getStatus()).thenReturn("open");
        when(session.getClientSecret()).thenReturn("cs_test_1_secret_abc");
        when(sessions.retrieve("cs_test_1")).thenReturn(session);

        assertThat(gateway.clientSecretFor("cs_test_1")).contains("cs_test_1_secret_abc");
    }

    @Test
    void returnsEmptyWhenTheSessionIsNoLongerOpen() throws StripeException {
        Session session = mock(Session.class);
        when(session.getStatus()).thenReturn("complete");
        when(sessions.retrieve("cs_test_1")).thenReturn(session);

        assertThat(gateway.clientSecretFor("cs_test_1")).isEmpty();
    }

    @Test
    void returnsEmptyWhenStripeCannotRetrieveTheSession() throws StripeException {
        when(sessions.retrieve("cs_missing")).thenThrow(mock(StripeException.class));

        assertThat(gateway.clientSecretFor("cs_missing")).isEmpty();
    }

    @Test
    void reconcileSettlesAPaidPendingTransactionAndReturnsTheFee() throws StripeException {
        Session session = mock(Session.class);
        when(session.getPaymentStatus()).thenReturn("paid");
        when(session.getPaymentIntent()).thenReturn("pi_1");
        when(sessions.retrieve("cs_1")).thenReturn(session);

        PaymentTransaction tx = mock(PaymentTransaction.class);
        when(tx.status()).thenReturn(PaymentTransaction.Status.PENDING);
        when(tx.sessionId()).thenReturn("cs_1");   // the settle reloads by session id inside its own tx (F8)
        when(tx.chargedAmount()).thenReturn(Money.of(new BigDecimal("90.00"), Currency.EUR));
        when(transactions.findBySessionId("cs_1")).thenReturn(java.util.Optional.of(tx));
        when(settlementReader.feeInChargeCurrency(any(), any()))
                .thenReturn(Money.of(new BigDecimal("2.91"), Currency.EUR));

        PaymentGateway.ReconcileResult result = gateway.reconcile("cs_1");

        assertThat(result).isInstanceOfSatisfying(PaymentGateway.Paid.class,
                paid -> assertThat(paid.fee()).isEqualTo(Money.of(new BigDecimal("2.91"), Currency.EUR)));
        verify(tx).settleSucceeded(any());
    }

    @Test
    void reconcileReturnsNotPaidForAnUnpaidSession() throws StripeException {
        Session session = mock(Session.class);
        when(session.getPaymentStatus()).thenReturn("unpaid");
        when(sessions.retrieve("cs_2")).thenReturn(session);

        assertThat(gateway.reconcile("cs_2")).isInstanceOf(PaymentGateway.NotPaid.class);
        verify(transactions, never()).findBySessionId(any());
    }

    @Test
    void reconcileReturnsNotPaidWhenStripeCannotBeReached() throws StripeException {
        when(sessions.retrieve("cs_3")).thenThrow(mock(StripeException.class));

        assertThat(gateway.reconcile("cs_3")).isInstanceOf(PaymentGateway.NotPaid.class);
    }
}
