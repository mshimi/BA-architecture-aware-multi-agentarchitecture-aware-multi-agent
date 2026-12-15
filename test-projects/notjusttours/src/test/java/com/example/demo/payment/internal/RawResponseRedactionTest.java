package com.example.demo.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * F9: the stored raw Stripe payload keeps its ledger shape and loses its people — billing subtrees gone
 * wherever they nest, ids/amounts untouched, unparseable input replaced (never stored raw), and the nightly
 * sweep gives history the same treatment exactly once.
 */
class RawResponseRedactionTest {

    private static final String RAW = """
            {"id":"pi_123","amount":9000,"currency":"eur",
             "receipt_email":"marie@example.com",
             "customer":"cus_9",
             "shipping":{"name":"Marie Laurent","address":{"city":"Paris"}},
             "latest_charge":{"id":"ch_1","amount":9000,
               "billing_details":{"name":"Marie Laurent","email":"marie@example.com",
                                  "address":{"line1":"1 Rue de X","city":"Paris"}},
               "receipt_url":"https://pay.stripe.com/receipts/live",
               "balance_transaction":{"id":"txn_1","fee":270,"net":8730}}}""";

    @Test
    void everyPiiSubtreeGoesAndEveryLedgerFactStays() {
        String redacted = RawResponseRedaction.redact(RAW);

        assertThat(redacted)
                .doesNotContain("billing_details").doesNotContain("Marie").doesNotContain("marie@example.com")
                .doesNotContain("receipt_url").doesNotContain("receipt_email")
                .doesNotContain("shipping").doesNotContain("cus_9").doesNotContain("Rue de X")
                .contains("pi_123").contains("ch_1").contains("txn_1")
                .contains("9000").contains("270").contains("8730").contains("eur");
    }

    @Test
    void unparseableInputIsReplacedNeverStoredRaw() {
        assertThat(RawResponseRedaction.redact("{broken json with \"email\":\"x@y.z\""))
                .isEqualTo(RawResponseRedaction.UNPARSEABLE);
        assertThat(RawResponseRedaction.redact(null)).isNull();
    }

    @Test
    void needsRedactionAnswersFromTheStoredText() {
        assertThat(RawResponseRedaction.needsRedaction(RAW)).isTrue();
        assertThat(RawResponseRedaction.needsRedaction(RawResponseRedaction.redact(RAW))).isFalse();
        assertThat(RawResponseRedaction.needsRedaction(null)).isFalse();
    }

    @Test
    void theSweepRedactsLegacyRowsAndThenSleeps() {
        PaymentTransactionRepository repository = mock(PaymentTransactionRepository.class);
        RawResponsePiiRedactionJob job = new RawResponsePiiRedactionJob(repository);

        PaymentTransaction legacy = PaymentTransaction.open("cs_1", UUID.randomUUID(),
                new BigDecimal("90.00"), "EUR");
        legacy.settleSucceeded(StripeSettlement.builder().paymentIntentId("pi_123").rawResponse(RAW).build());
        when(repository.findWithUnredactedRawResponse(any())).thenReturn(List.of(legacy));

        job.sweep();

        assertThat(legacy.settlement().rawResponse()).doesNotContain("billing_details").contains("pi_123");
        verify(repository).saveAll(List.of(legacy));

        // The clean day: nothing found, nothing written.
        when(repository.findWithUnredactedRawResponse(any())).thenReturn(List.of());
        job.sweep();
        verify(repository, never()).saveAll(List.of());
    }
}
