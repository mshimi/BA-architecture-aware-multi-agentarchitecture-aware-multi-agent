package com.example.demo.payment.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** The refund records, keyed by the caller's {@code refundRef} — what a cash-out verification reads. */
interface PaymentRefundRepository extends JpaRepository<PaymentRefund, java.util.UUID> {

    Optional<PaymentRefund> findByRefundRef(String refundRef);
}
