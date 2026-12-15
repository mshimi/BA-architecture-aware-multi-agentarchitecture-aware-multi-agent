package com.example.demo.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.payment.PaymentEvent;
import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.stripe.StripeClient;
import com.stripe.exception.ApiException;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;

/**
 * The refund path of the Stripe gateway — everything around the actual HTTP call, which is faked at the
 * {@link StripeClient} seam. What must hold: only a SUCCEEDED charge refunds, never more than was charged
 * and never in another currency, the command's {@code refundRef} becomes Stripe's idempotency key, the
 * {@link PaymentEvent.Refunded} is published only when Stripe accepted, and a provider error comes back as
 * a failure — not an exception, and not an event.
 */
class StripePaymentGatewayRefundTest {

    private static final String SESSION = "cs_test_123";

    private final StripeClient stripe = mock(StripeClient.class, Mockito.RETURNS_DEEP_STUBS);
    private final PaymentTransactionRepository transactions = mock(PaymentTransactionRepository.class);
    private final PaymentRefundRepository refunds = mock(PaymentRefundRepository.class);
    private final StripeSettlementReader settlements = mock(StripeSettlementReader.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final StripePaymentGateway gateway =
            new StripePaymentGateway(stripe, transactions, refunds, settlements, events, NoOpTransactions.manager());

    private final UUID orderId = UUID.randomUUID();

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    /** A transaction whose 200.00 EUR charge has settled SUCCEEDED — the only refundable state. */
    private PaymentTransaction paidTransaction() {
        PaymentTransaction tx = PaymentTransaction.open(SESSION, orderId, new BigDecimal("200.00"), "EUR");
        tx.settleSucceeded(null);
        return tx;
    }

    private PaymentGateway.RefundRequest request(Money amount, String refundRef) {
        return new PaymentGateway.RefundRequest(SESSION, "BKG-EX0001", amount, eur(amount == null ? "0"
                : amount.amount().toPlainString()), refundRef, "complaint");
    }

    private void stripeWillAcceptTheRefund() throws Exception {
        Session session = new Session();
        session.setPaymentIntent("pi_123");
        when(stripe.checkout().sessions().retrieve(SESSION)).thenReturn(session);
        Refund refund = new Refund();
        refund.setId("re_123");
        when(stripe.refunds().create(any(RefundCreateParams.class), any(RequestOptions.class)))
                .thenReturn(refund);
    }

    @Test
    void aPartialRefundOfAPaidChargeSucceedsAndAnnouncesItself() throws Exception {
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));
        stripeWillAcceptTheRefund();

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result =
                gateway.refund(request(eur("30.00"), "complaint-1"));

        assertThat(result).isInstanceOf(Result.Success.class);
        ArgumentCaptor<PaymentEvent.Refunded> published = ArgumentCaptor.forClass(PaymentEvent.Refunded.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).satisfies(event -> {
            assertThat(event.orderId()).isEqualTo(orderId);
            assertThat(event.bookingReference()).isEqualTo("BKG-EX0001");
            assertThat(event.amount()).isEqualTo(eur("30.00"));
            assertThat(event.refundRef()).isEqualTo("complaint-1");
        });
    }

    @Test
    void theRefundRefKeysStripesIdempotencyGuard() throws Exception {
        // A retried command must replay at Stripe, not refund twice — the command key IS the provider key.
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));
        stripeWillAcceptTheRefund();

        gateway.refund(request(eur("30.00"), "complaint-1"));

        ArgumentCaptor<RequestOptions> options = ArgumentCaptor.forClass(RequestOptions.class);
        verify(stripe.refunds()).create(any(RefundCreateParams.class), options.capture());
        assertThat(options.getValue().getIdempotencyKey()).isEqualTo("refund:complaint-1");
    }

    @Test
    void theRefundedAmountIsConvertedToMinorUnitsForStripe() throws Exception {
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));
        stripeWillAcceptTheRefund();

        gateway.refund(request(eur("30.50"), "complaint-1"));

        ArgumentCaptor<RefundCreateParams> params = ArgumentCaptor.forClass(RefundCreateParams.class);
        verify(stripe.refunds()).create(params.capture(), any(RequestOptions.class));
        assertThat(params.getValue().getAmount()).isEqualTo(3050L);
        assertThat(params.getValue().getPaymentIntent()).isEqualTo("pi_123");
    }

    @Test
    void aSessionWithNoLocalTransactionIsNotRefundable() {
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.empty());

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result =
                gateway.refund(request(eur("30.00"), "complaint-1"));

        assertThat(result).isEqualTo(Result.failure(PaymentGateway.RefundFailure.NOT_REFUNDABLE));
        verifyNoInteractions(events);
    }

    @Test
    void anUnpaidChargeIsNotRefundable() {
        PaymentTransaction pending = PaymentTransaction.open(SESSION, orderId, new BigDecimal("200.00"), "EUR");
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(pending));

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result =
                gateway.refund(request(eur("30.00"), "complaint-1"));

        assertThat(result).isEqualTo(Result.failure(PaymentGateway.RefundFailure.NOT_REFUNDABLE));
    }

    @Test
    void moreThanWasChargedCannotBeRefunded() {
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result =
                gateway.refund(request(eur("200.01"), "complaint-1"));

        assertThat(result).isEqualTo(Result.failure(PaymentGateway.RefundFailure.INVALID_AMOUNT));
        verifyNoInteractions(events);
    }

    @Test
    void aRefundInAnotherCurrencyThanTheChargeIsRefused() {
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result = gateway.refund(
                new PaymentGateway.RefundRequest(SESSION, "BKG-EX0001",
                        Money.of(new BigDecimal("30.00"), Currency.USD), eur("30.00"), "complaint-1", null));

        assertThat(result).isEqualTo(Result.failure(PaymentGateway.RefundFailure.INVALID_AMOUNT));
    }

    @Test
    void aStripeErrorComesBackAsAFailureAndNothingIsAnnounced() throws Exception {
        // The event is what settles the ledger — publishing it for a refund Stripe rejected would put a
        // cash move in the books that never happened.
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));
        when(stripe.checkout().sessions().retrieve(SESSION))
                .thenThrow(new ApiException("boom", null, null, 500, null));

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result =
                gateway.refund(request(eur("30.00"), "complaint-1"));

        assertThat(result).isEqualTo(Result.failure(PaymentGateway.RefundFailure.GATEWAY_ERROR));
        verifyNoInteractions(events);
    }

    @Test
    void refundingExactlyWhatWasChargedIsAllowed() throws Exception {
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));
        stripeWillAcceptTheRefund();

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result =
                gateway.refund(request(eur("200.00"), "cancel-1"));

        assertThat(result).isInstanceOf(Result.Success.class);
    }

    @Test
    void theCapIsWhatIsLeftOfTheChargeNotTheCharge() {
        // 200 charged, 180 already back (any origin — the webhook mirrors Stripe's cumulative total):
        // refunding another 30 would overdraw the charge, and must fail HERE, not at Stripe.
        PaymentTransaction tx = paidTransaction();
        tx.recordRefundedTotal(new BigDecimal("180.00"));
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(tx));

        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result =
                gateway.refund(request(eur("30.00"), "complaint-2"));

        assertThat(result).isEqualTo(Result.failure(PaymentGateway.RefundFailure.INVALID_AMOUNT));
        verifyNoInteractions(events);
    }

    @Test
    void whatIsLeftOfAPartlyRefundedChargeCanStillBeRefunded() throws Exception {
        PaymentTransaction tx = paidTransaction();
        tx.recordRefundedTotal(new BigDecimal("180.00"));
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(tx));
        stripeWillAcceptTheRefund();

        assertThat(gateway.refund(request(eur("20.00"), "complaint-2")))
                .isInstanceOf(Result.Success.class);
    }

    @Test
    void aSuccessfulRefundWritesItsDurableRecord() throws Exception {
        // The row is what a later cash-out verifies against — the command must leave it in the same tx.
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));
        stripeWillAcceptTheRefund();

        gateway.refund(request(eur("30.00"), "complaint-1"));

        ArgumentCaptor<PaymentRefund> saved = ArgumentCaptor.forClass(PaymentRefund.class);
        verify(refunds).save(saved.capture());
        assertThat(saved.getValue()).satisfies(refund -> {
            assertThat(refund.refundRef()).isEqualTo("complaint-1");
            assertThat(refund.providerRefundId()).isEqualTo("re_123");
            assertThat(refund.orderId()).isEqualTo(orderId);
            assertThat(refund.amount()).isEqualByComparingTo(new BigDecimal("30.00"));
            assertThat(refund.currency()).isEqualTo("EUR");
            assertThat(refund.status()).isEqualTo(PaymentRefund.Status.COMMANDED);
        });
    }

    @Test
    void aReplayedRefundRefDoesNotDuplicateItsRecord() throws Exception {
        when(transactions.findBySessionId(SESSION)).thenReturn(Optional.of(paidTransaction()));
        stripeWillAcceptTheRefund();
        when(refunds.findByRefundRef("complaint-1")).thenReturn(Optional.of(
                PaymentRefund.commanded("complaint-1", "re_123", SESSION, orderId, "BKG-EX0001",
                        eur("30.00"), eur("30.00"), java.time.Instant.now())));

        gateway.refund(request(eur("30.00"), "complaint-1"));

        verify(refunds, Mockito.never()).save(any());
    }

    @Test
    void refundForAnswersFromTheRecordAndAbsenceIsEmpty() {
        when(refunds.findByRefundRef("complaint-1")).thenReturn(Optional.of(
                PaymentRefund.commanded("complaint-1", "re_123", SESSION, orderId, "BKG-EX0001",
                        eur("30.00"), eur("30.00"), java.time.Instant.now())));

        assertThat(gateway.refundFor("complaint-1")).hasValueSatisfying(record -> {
            assertThat(record.amount()).isEqualTo(eur("30.00"));
            assertThat(record.confirmed()).isFalse();
        });
        assertThat(gateway.refundFor("invented")).isEmpty();
    }
}
