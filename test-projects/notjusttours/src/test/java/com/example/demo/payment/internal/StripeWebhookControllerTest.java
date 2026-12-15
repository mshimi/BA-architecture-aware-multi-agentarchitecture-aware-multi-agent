package com.example.demo.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.payment.PaymentEvent;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.web.IntegrationIpCooldown;
import com.stripe.StripeClient;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * Unit-tests {@link StripeWebhookController} with a real signature (built with the test secret): a paid session
 * settles the transaction once and publishes {@link PaymentEvent.Succeeded} (fee falls back to the estimate when
 * the session carries no payment intent), an expired session publishes {@link PaymentEvent.Failed}, a bad
 * signature is rejected with 400, and a redelivered event is a no-op.
 */
class StripeWebhookControllerTest {

    private static final String SECRET = "whsec_test_secret";

    private PaymentTransactionRepository transactions;
    private PaymentRefundRepository refunds;
    private StripeSettlementReader settlementReader;
    private ApplicationEventPublisher events;
    private StripeWebhookController controller;
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        StripeClient stripe = mock(StripeClient.class);
        transactions = mock(PaymentTransactionRepository.class);
        // A real reader over a mocked client: with no payment intent on the session it reads nothing and the
        // fee falls back to the estimate — exactly what these tests assert.
        settlementReader = new StripeSettlementReader(stripe, 5000);
        events = mock(ApplicationEventPublisher.class);
        refunds = mock(PaymentRefundRepository.class);
        controller = new StripeWebhookController(transactions, refunds, settlementReader, events, NoOpTransactions.manager(), SECRET);
    }

    @Test
    void aPaidSessionSettlesTheTransactionAndPublishesSucceeded() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_1", orderId, new BigDecimal("90.00"), "EUR");
        when(transactions.findBySessionId("cs_test_1")).thenReturn(Optional.of(tx));

        ResponseEntity<String> response = send(completed("cs_test_1", "paid"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(tx.status()).isEqualTo(PaymentTransaction.Status.SUCCEEDED);

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(PaymentEvent.Succeeded.class, succeeded -> {
            assertThat(succeeded.orderId()).isEqualTo(orderId);
            assertThat(succeeded.sessionId()).isEqualTo("cs_test_1");
            // No payment intent on the session → the modelled fee: 90.00 * 2.9% + 0.30 = 2.91 EUR.
            assertThat(succeeded.fee()).isEqualTo(Money.of(new BigDecimal("2.91"), Currency.EUR));
        });
    }

    @Test
    void anExpiredSessionPublishesFailed() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_2", orderId, new BigDecimal("50.00"), "EUR");
        when(transactions.findBySessionId("cs_test_2")).thenReturn(Optional.of(tx));

        ResponseEntity<String> response = send(expired("cs_test_2"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(tx.status()).isEqualTo(PaymentTransaction.Status.FAILED);
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOf(PaymentEvent.Failed.class);
    }

    @Test
    void aBadSignatureIsRejected() {
        var request = new MockHttpServletRequest();
        ResponseEntity<String> response = controller.webhook(
                completed("cs_test_1", "paid"), "t=1,v1=deadbeef", request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(IntegrationIpCooldown.wasRejected(request)).isTrue();
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void missingAndMalformedSignaturesAreMarkedBeforeJsonParsing() {
        for (String signature : new String[]{null, "", "t", "t=invalid,v1=bad"}) {
            var request = new MockHttpServletRequest();
            var response = controller.webhook("{malformed", signature, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(IntegrationIpCooldown.wasRejected(request)).isTrue();
        }
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void aBlankWebhookSecretIsRejectedFailClosed() {
        // Fail-closed: an unconfigured secret must never HMAC-verify against an empty key (that would accept forgeries).
        StripeWebhookController unconfigured = new StripeWebhookController(transactions, refunds, settlementReader, events, NoOpTransactions.manager(), "");

        var request = new MockHttpServletRequest();
        ResponseEntity<String> response = unconfigured.webhook(
                completed("cs_test_1", "paid"), "t=1,v1=whatever", request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(IntegrationIpCooldown.wasRejected(request)).isFalse();
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void aPaidSessionOnACancelledTransactionRaisesTheOpsAlert() {
        // The F1 scenario: the session was cancelled locally (supersede / expiry sweep) while the customer still had
        // the embedded checkout mounted, and they paid anyway. This used to return 200 and vanish.
        PaymentTransaction tx = PaymentTransaction.open("cs_test_3", orderId, new BigDecimal("90.00"), "EUR");
        tx.settle(PaymentTransaction.Status.CANCELLED);
        when(transactions.findBySessionId("cs_test_3")).thenReturn(Optional.of(tx));

        ResponseEntity<String> response = send(completed("cs_test_3", "paid"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK); // still acknowledged — Stripe must not retry
        assertThat(tx.status()).isEqualTo(PaymentTransaction.Status.CANCELLED); // not silently overturned either

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(PaymentEvent.Unreconciled.class, alert -> {
            assertThat(alert.orderId()).isEqualTo(orderId);
            assertThat(alert.sessionId()).isEqualTo("cs_test_3");
            assertThat(alert.reason()).isEqualTo("cancelled-then-paid");
        });
    }

    @Test
    void aPaidSessionWithNoLocalTransactionRaisesTheOpsAlertWithTheMetadataOrderId() {
        when(transactions.findBySessionId("cs_test_4")).thenReturn(Optional.empty());

        ResponseEntity<String> response = send(completedWithOrderMetadata("cs_test_4", orderId));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(PaymentEvent.Unreconciled.class, alert -> {
            // No local record to read the order from — recovered from the session metadata the gateway stamped.
            assertThat(alert.orderId()).isEqualTo(orderId);
            assertThat(alert.reason()).isEqualTo("no-local-record");
        });
    }

    @Test
    void anUnpaidSessionIsNotTreatedAsAMismatch() {
        // payment_status != paid is an async method still clearing, not money taken — no alert, no noise.
        when(transactions.findBySessionId("cs_test_5")).thenReturn(Optional.empty());

        send(completed("cs_test_5", "unpaid"));

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void aRedeliveredEventIsANoOp() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_1", orderId, new BigDecimal("90.00"), "EUR");
        when(transactions.findBySessionId("cs_test_1")).thenReturn(Optional.of(tx));

        send(completed("cs_test_1", "paid"));
        send(completed("cs_test_1", "paid")); // Stripe redelivers the same event

        verify(events, times(1)).publishEvent(any(Object.class)); // settle() is one-shot → only the first delivery acts
    }

    @Test
    void aFailedSettlementReadStillRecordsThePaymentIntentId() {
        // F2: the read fails (mocked client → null settlement) but the intent id was on the webhook itself —
        // without recording it, the charge.updated enrichment can never find this row and the estimate is permanent.
        PaymentTransaction tx = PaymentTransaction.open("cs_test_6", orderId, new BigDecimal("90.00"), "EUR");
        when(transactions.findBySessionId("cs_test_6")).thenReturn(Optional.of(tx));

        send(completedWithIntent("cs_test_6", "pi_test_6"));

        assertThat(tx.status()).isEqualTo(PaymentTransaction.Status.SUCCEEDED);
        assertThat(tx.settlement()).isNotNull();
        assertThat(tx.settlement().paymentIntentId()).isEqualTo("pi_test_6");
        assertThat(tx.hasSettlementFee()).isFalse(); // the fee is still the estimate, awaiting charge.updated
    }

    @Test
    void aChargeRefundMirrorsTheCumulativeTotalIdempotently() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_7", orderId, new BigDecimal("90.00"), "EUR");
        tx.settleSucceeded(StripeSettlement.intentOnly("pi_test_7"));
        when(transactions.findBySettlementPaymentIntentId("pi_test_7")).thenReturn(Optional.of(tx));

        send(chargeRefunded("pi_test_7", 2500)); // 25.00 EUR back
        send(chargeRefunded("pi_test_7", 2500)); // Stripe redelivers — SET semantics, same total

        assertThat(tx.refundedAmount()).isEqualByComparingTo(new BigDecimal("25.00"));

        send(chargeRefunded("pi_test_7", 9000)); // a second partial refund — the cumulative total moves
        assertThat(tx.refundedAmount()).isEqualByComparingTo(new BigDecimal("90.00"));
        verify(events, never()).publishEvent(any(Object.class)); // recording a total is not an alert
    }

    @Test
    void aDashboardRefundRaisesTheAlertAndFeedsFinanceButACommandedOneStaysSilent() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_8", orderId, new BigDecimal("90.00"), "EUR");
        tx.settleSucceeded(StripeSettlement.intentOnly("pi_test_8"));
        when(transactions.findBySettlementPaymentIntentId("pi_test_8")).thenReturn(Optional.of(tx));

        // Our own refund command stamps refund_ref on the refund — its ledger settled on the command path.
        send(refundCreated("pi_test_8", "{\"refund_ref\":\"complaint-1\"}"));
        verify(events, never()).publishEvent(any(Object.class));

        // A refund without the stamp was made in the Stripe dashboard. Two events go out: the ops alert
        // (a human should know money moved outside the system), and beside it the order-scoped Refunded —
        // booking blank, "stripe:" refundRef — that finance auto-reflects when the order has one revenue.
        send(refundCreated("pi_test_8", null));
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events, times(2)).publishEvent(published.capture());
        assertThat(published.getAllValues().get(0)).isInstanceOfSatisfying(PaymentEvent.Unreconciled.class,
                alert -> {
                    assertThat(alert.orderId()).isEqualTo(orderId);
                    assertThat(alert.sessionId()).isEqualTo("cs_test_8");
                    assertThat(alert.reason()).isEqualTo("dashboard-refund");
                });
        assertThat(published.getAllValues().get(1)).isInstanceOfSatisfying(PaymentEvent.Refunded.class,
                refunded -> {
                    assertThat(refunded.orderId()).isEqualTo(orderId);
                    assertThat(refunded.bookingReference()).isNull(); // Stripe never knows the booking
                    assertThat(refunded.refundRef()).isEqualTo("stripe:re_1");
                    assertThat(refunded.amount()).isEqualTo(Money.of(new BigDecimal("25.00"), Currency.EUR));
                    assertThat(refunded.actualEur()).isNotNull(); // an EUR charge carries its EUR figure
                });
    }

    @Test
    void ourOwnEchoConfirmsTheRefundRecord() {
        // The command wrote the row COMMANDED; Stripe's echo, finally read for its status, proves the money
        // moved — the row a cash-out verifies against turns CONFIRMED.
        PaymentTransaction tx = PaymentTransaction.open("cs_test_8", orderId, new BigDecimal("90.00"), "EUR");
        tx.settleSucceeded(StripeSettlement.intentOnly("pi_test_8"));
        when(transactions.findBySettlementPaymentIntentId("pi_test_8")).thenReturn(Optional.of(tx));
        PaymentRefund commanded = PaymentRefund.commanded("complaint-1", null, "cs_test_8", orderId,
                "BKG-EX0001", Money.of(new BigDecimal("25.00"), Currency.EUR), null, java.time.Instant.now());
        when(refunds.findByRefundRef("complaint-1")).thenReturn(Optional.of(commanded));

        send(refundCreated("pi_test_8", "{\"refund_ref\":\"complaint-1\"}"));

        assertThat(commanded.status()).isEqualTo(PaymentRefund.Status.CONFIRMED);
        assertThat(commanded.confirmedAt()).isNotNull();
        assertThat(commanded.providerRefundId()).isEqualTo("re_1");
    }

    @Test
    void aFailedEchoLeavesTheRecordUnconfirmed() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_8", orderId, new BigDecimal("90.00"), "EUR");
        tx.settleSucceeded(StripeSettlement.intentOnly("pi_test_8"));
        when(transactions.findBySettlementPaymentIntentId("pi_test_8")).thenReturn(Optional.of(tx));
        PaymentRefund commanded = PaymentRefund.commanded("complaint-1", null, "cs_test_8", orderId,
                "BKG-EX0001", Money.of(new BigDecimal("25.00"), Currency.EUR), null, java.time.Instant.now());
        when(refunds.findByRefundRef("complaint-1")).thenReturn(Optional.of(commanded));

        send(refundCreated("pi_test_8", "{\"refund_ref\":\"complaint-1\"}", "failed"));

        assertThat(commanded.status()).isEqualTo(PaymentRefund.Status.COMMANDED);
        assertThat(commanded.confirmedAt()).isNull();
    }

    @Test
    void aDashboardRefundGetsItsOwnConfirmedRecord() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_8", orderId, new BigDecimal("90.00"), "EUR");
        tx.settleSucceeded(StripeSettlement.intentOnly("pi_test_8"));
        when(transactions.findBySettlementPaymentIntentId("pi_test_8")).thenReturn(Optional.of(tx));

        send(refundCreated("pi_test_8", null));

        ArgumentCaptor<PaymentRefund> saved = ArgumentCaptor.forClass(PaymentRefund.class);
        verify(refunds).save(saved.capture());
        assertThat(saved.getValue()).satisfies(record -> {
            assertThat(record.refundRef()).isEqualTo("stripe:re_1");
            assertThat(record.status()).isEqualTo(PaymentRefund.Status.CONFIRMED);
            assertThat(record.amount()).isEqualByComparingTo(new BigDecimal("25.00"));
            assertThat(record.orderId()).isEqualTo(orderId);
        });
    }

    @Test
    void aDisputeRaisesTheOpsAlert() {
        PaymentTransaction tx = PaymentTransaction.open("cs_test_9", orderId, new BigDecimal("90.00"), "EUR");
        tx.settleSucceeded(StripeSettlement.intentOnly("pi_test_9"));
        when(transactions.findBySettlementPaymentIntentId("pi_test_9")).thenReturn(Optional.of(tx));

        send(disputeCreated("pi_test_9"));

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(PaymentEvent.Unreconciled.class, alert ->
                assertThat(alert.reason()).isEqualTo("dispute"));
    }

    // --- helpers ---

    private ResponseEntity<String> send(String payload) {
        long timestamp = System.currentTimeMillis() / 1000L;
        String signature = hmacSha256(SECRET, timestamp + "." + payload);
        return controller.webhook(payload, "t=" + timestamp + ",v1=" + signature,
                new MockHttpServletRequest());
    }

    private static String completed(String sessionId, String paymentStatus) {
        return "{\"id\":\"evt_" + sessionId + "\",\"object\":\"event\",\"type\":\"checkout.session.completed\","
                + "\"data\":{\"object\":{\"id\":\"" + sessionId + "\",\"object\":\"checkout.session\","
                + "\"payment_status\":\"" + paymentStatus + "\"}}}";
    }

    /** A paid session carrying the {@code order_id} metadata the gateway stamps on every session it opens. */
    private static String completedWithOrderMetadata(String sessionId, UUID orderId) {
        return "{\"id\":\"evt_" + sessionId + "\",\"object\":\"event\",\"type\":\"checkout.session.completed\","
                + "\"data\":{\"object\":{\"id\":\"" + sessionId + "\",\"object\":\"checkout.session\","
                + "\"payment_status\":\"paid\",\"metadata\":{\"order_id\":\"" + orderId + "\"}}}}";
    }

    private static String expired(String sessionId) {
        return "{\"id\":\"evt_" + sessionId + "\",\"object\":\"event\",\"type\":\"checkout.session.expired\","
                + "\"data\":{\"object\":{\"id\":\"" + sessionId + "\",\"object\":\"checkout.session\"}}}";
    }

    /** A paid session carrying its payment intent — what the F2 guard records when the settlement read fails. */
    private static String completedWithIntent(String sessionId, String paymentIntentId) {
        return "{\"id\":\"evt_" + sessionId + "\",\"object\":\"event\",\"type\":\"checkout.session.completed\","
                + "\"data\":{\"object\":{\"id\":\"" + sessionId + "\",\"object\":\"checkout.session\","
                + "\"payment_status\":\"paid\",\"payment_intent\":\"" + paymentIntentId + "\"}}}";
    }

    private static String chargeRefunded(String paymentIntentId, long amountRefundedMinor) {
        return "{\"id\":\"evt_refund_" + amountRefundedMinor + "\",\"object\":\"event\",\"type\":\"charge.refunded\","
                + "\"data\":{\"object\":{\"id\":\"ch_1\",\"object\":\"charge\",\"payment_intent\":\""
                + paymentIntentId + "\",\"currency\":\"eur\",\"amount_refunded\":" + amountRefundedMinor + "}}}";
    }

    private static String refundCreated(String paymentIntentId, String metadataJson) {
        return refundCreated(paymentIntentId, metadataJson, "succeeded");
    }

    private static String refundCreated(String paymentIntentId, String metadataJson, String status) {
        return "{\"id\":\"evt_re_1\",\"object\":\"event\",\"type\":\"refund.created\","
                + "\"data\":{\"object\":{\"id\":\"re_1\",\"object\":\"refund\",\"payment_intent\":\""
                + paymentIntentId + "\",\"amount\":2500,\"currency\":\"eur\",\"status\":\"" + status + "\""
                + (metadataJson == null ? "" : ",\"metadata\":" + metadataJson) + "}}}";
    }

    private static String disputeCreated(String paymentIntentId) {
        return "{\"id\":\"evt_dp_1\",\"object\":\"event\",\"type\":\"charge.dispute.created\","
                + "\"data\":{\"object\":{\"id\":\"dp_1\",\"object\":\"dispute\",\"payment_intent\":\""
                + paymentIntentId + "\",\"amount\":9000,\"currency\":\"eur\"}}}";
    }

    private static String hmacSha256(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
