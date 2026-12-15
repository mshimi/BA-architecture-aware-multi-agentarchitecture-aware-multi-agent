package com.example.demo.payment.internal;

import com.example.demo.shared.cron.CronJob;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Redacts the PII out of {@code raw_response} payloads stored before redaction existed (F9).
 *
 * <p>New settlements are redacted at write time ({@link StripeSettlementReader}); this sweep is for
 * history — every transaction whose stored payload still carries a billing subtree gets the same
 * treatment, a bounded page per night. The work list empties once and the job no-ops forever after,
 * which is cheaper and safer than a one-shot migration script in a schema-from-entities codebase.
 */
@Component
class RawResponsePiiRedactionJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(RawResponsePiiRedactionJob.class);

    /** Rows per night — generous against the real table size, bounded against a surprise. */
    private static final int PAGE = 200;

    private final PaymentTransactionRepository transactions;

    RawResponsePiiRedactionJob(PaymentTransactionRepository transactions) {
        this.transactions = transactions;
    }

    @Override
    public String name() {
        return "pii-redaction";
    }

    // @Transactional sits on the interface-declared entry point, not on sweep(): run() -> sweep() is
    // self-invocation, so an annotation on the inner method would be silently bypassed. sweep() itself
    // stays — RawResponseRedactionTest exercises it directly (no proxy there, as before).
    @Override
    @Transactional
    public void run() {
        sweep();
    }

    void sweep() {
        List<PaymentTransaction> withPii = transactions.findWithUnredactedRawResponse(PageRequest.of(0, PAGE));
        if (withPii.isEmpty()) {
            return;
        }
        for (PaymentTransaction transaction : withPii) {
            transaction.settlement().redactRawResponse();
        }
        transactions.saveAll(withPii);
        log.info("Redacted the raw Stripe payload of {} pre-redaction transaction(s)", withPii.size());
    }
}
