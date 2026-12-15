package com.example.demo.payment.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data store for {@link PaymentTransaction} — package-private to the payment module. */
interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, java.util.UUID> {

    Optional<PaymentTransaction> findBySessionId(String sessionId);

    /** By the Stripe payment-intent id recorded on the settlement — used to enrich on the {@code charge.updated} event. */
    Optional<PaymentTransaction> findBySettlementPaymentIntentId(String paymentIntentId);

    /**
     * The order's newest transaction in {@code status} — the refund/dispute webhooks' fallback lookup for a
     * row settled before the payment-intent id was reliably recorded (pre-F2), keyed by the {@code order_id}
     * metadata the gateway stamps on every payment intent.
     */
    Optional<PaymentTransaction> findFirstByOrderIdAndStatusOrderByCreatedAtDesc(
            java.util.UUID orderId, PaymentTransaction.Status status);

    /**
     * Rows whose stored raw payload still carries PII — written before redaction existed. The redaction
     * sweep's work list; empties once and stays empty.
     */
    @org.springframework.data.jpa.repository.Query("""
            select t from PaymentTransaction t
            where t.settlement.rawResponse like '%"billing_details"%'
               or t.settlement.rawResponse like '%"receipt_email"%'
            """)
    java.util.List<PaymentTransaction> findWithUnredactedRawResponse(org.springframework.data.domain.Pageable page);
}
