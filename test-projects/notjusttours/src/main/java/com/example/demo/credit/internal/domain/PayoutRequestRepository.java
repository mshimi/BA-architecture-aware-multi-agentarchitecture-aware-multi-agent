package com.example.demo.credit.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for the payout desk. The held money is NOT here — it lives in the movement log. */
public interface PayoutRequestRepository extends JpaRepository<PayoutRequest, UUID> {

    /** The customer's own asks, newest first — the storefront credits page's list. */
    List<PayoutRequest> findByCustomerIdOrderByRequestedAtDesc(UUID customerId);

    /** The desk, one status — {@code REQUESTED} is the operator's inbox. */
    List<PayoutRequest> findByStatusOrderByRequestedAtAsc(PayoutRequest.Status status);

    /** The whole desk, newest first — the history view. */
    List<PayoutRequest> findAllByOrderByRequestedAtDesc();
}
