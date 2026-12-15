package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.CreditEvent;
import com.example.demo.credit.internal.application.PayoutRequests;
import com.example.demo.credit.internal.domain.CreditException;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.PayoutRequest;
import com.example.demo.credit.internal.domain.PayoutRequestRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link PayoutRequests}. The hold and its two endings live on the account aggregate; this class
 * orchestrates the desk row beside them and carries {@code AdministerCreditUseCase}'s payout verification
 * over to the request's total: an approval must name a payment refund that actually moved the money.
 *
 * <p>The whoever-commits-first property the module documents is inherited for free: the request's hold and a
 * checkout's hold meet on the same lots and the same {@code @Version}, so a race is a lost update, never an
 * overdraft — and once held, the money is invisible to every balance and every checkout until decided.
 */
@UseCase
class PayoutRequestsUseCase implements PayoutRequests {

    private static final Logger log = LoggerFactory.getLogger(PayoutRequestsUseCase.class);

    private final PayoutRequestRepository requests;
    private final CustomerCreditAccountRepository accounts;
    private final com.example.demo.credit.internal.external.PaymentsGateway payments;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final com.example.demo.shared.idempotency.IdempotencyClaims idempotency;

    PayoutRequestsUseCase(PayoutRequestRepository requests, CustomerCreditAccountRepository accounts,
            com.example.demo.credit.internal.external.PaymentsGateway payments,
            ApplicationEventPublisher events, Clock clock,
            com.example.demo.shared.idempotency.IdempotencyClaims idempotency) {
        this.requests = requests;
        this.accounts = accounts;
        this.payments = payments;
        this.events = events;
        this.clock = clock;
        this.idempotency = idempotency;
    }

    @Override
    @Transactional
    public PayoutRequest request(UUID customerId, Money amount, String destination, String idempotencyKey) {
        // Claimed first, in this same transaction: a double-click bounces off the unique constraint as
        // 409 IDEMPOTENT_REPLAY, while a rollback below (insufficient credit, frozen account) releases the
        // key so a corrected retry is not locked out. docs/features/idempotency-keys.md.
        idempotency.claim("payout-request", idempotencyKey, customerId);
        CustomerCreditAccount account = require(customerId);
        PayoutRequest request = PayoutRequest.open(Ids.newId(), customerId, amount, destination,
                clock.instant());
        // The hold FIRST: if the refundable credit does not cover the ask, this throws and no desk row
        // exists — a request that never held anything would be a promise the ledger knows nothing about.
        account.holdForPayout(request.id(), amount, clock.instant(), customerId);
        accounts.save(account);
        PayoutRequest saved = requests.save(request);
        events.publishEvent(new CreditEvent.PayoutRequested(saved.id(), customerId,
                amount.toString(), clock.instant()));
        return saved;
    }

    @Override
    @Transactional
    public void withdraw(UUID customerId, UUID requestId) {
        PayoutRequest request = requests.findById(requestId)
                .filter(found -> found.customerId().equals(customerId)) // foreign asks read as absent
                .orElseThrow(() -> new CreditException.PayoutRequestNotFound(requestId));
        request.withdraw(clock.instant());
        releaseHold(request, "payout request withdrawn by the customer");
        requests.save(request);
    }

    @Override
    @Transactional
    public void approve(UUID requestId, String payoutRef, String note, UUID by) {
        if (payoutRef == null || payoutRef.isBlank()) {
            throw new IllegalArgumentException(
                    "an approval records how the money went back — name the payout");
        }
        PayoutRequest request = requests.findById(requestId)
                .orElseThrow(() -> new CreditException.PayoutRequestNotFound(requestId));
        String ref = payoutRef.trim();
        verifyPayout(request, ref);
        request.approve(ref, note, by, clock.instant()); // refuses unless still REQUESTED — before money moves

        CustomerCreditAccount account = require(request.customerId());
        List<CreditMovement> standing = accounts.standingHoldFor(requestId);
        if (standing.isEmpty()) {
            // The hold is the request's substance; a decided-looking row with no hold means the ledger and
            // the desk disagree — refuse rather than mint a REFUND_OUT over nothing.
            throw new CreditException.PayoutRequestNotOpen(requestId, "missing its hold");
        }
        account.settlePayout(standing, ref, clock.instant(), by);
        accounts.save(account);
        requests.save(request);
        events.publishEvent(new CreditEvent.PayoutRequestDecided(requestId, request.customerId(), true, by,
                clock.instant()));
    }

    @Override
    @Transactional
    public void reject(UUID requestId, String note, UUID by) {
        PayoutRequest request = requests.findById(requestId)
                .orElseThrow(() -> new CreditException.PayoutRequestNotFound(requestId));
        request.reject(note, by, clock.instant());
        releaseHold(request, "payout request rejected"
                + (note == null || note.isBlank() ? "" : ": " + note.trim()));
        requests.save(request);
        events.publishEvent(new CreditEvent.PayoutRequestDecided(requestId, request.customerId(), false, by,
                clock.instant()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayoutRequest> listFor(UUID customerId) {
        return requests.findByCustomerIdOrderByRequestedAtDesc(customerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayoutRequest> desk(boolean pendingOnly) {
        return pendingOnly
                ? requests.findByStatusOrderByRequestedAtAsc(PayoutRequest.Status.REQUESTED)
                : requests.findAllByOrderByRequestedAtDesc();
    }

    private void releaseHold(PayoutRequest request, String why) {
        List<CreditMovement> standing = accounts.standingHoldFor(request.id());
        if (standing.isEmpty()) {
            return; // already released — redelivery / a double-click; ordinary
        }
        CustomerCreditAccount account = require(request.customerId());
        account.release(standing, "RELEASE:" + request.id(), clock.instant(), null, why);
        accounts.save(account);
    }

    /**
     * The refund behind {@code payoutRef} must exist and agree with the REQUEST's total — the same contract
     * {@code AdministerCreditUseCase.cashOut} enforces per lot, read against the ask: exact where currencies
     * match, via the refund's stated EUR cash where the request is EUR, and on the operator's word (loudly
     * logged) where they legitimately cross.
     */
    private void verifyPayout(PayoutRequest request, String payoutRef) {
        com.example.demo.credit.internal.external.PaymentsGateway.Refund refund =
                payments.refundFor(payoutRef).orElseThrow(() -> new CreditException.PayoutNotVerified(
                        payoutRef, "no payment refund carries this reference"));
        Money asked = request.amount();
        if (refund.amount() != null && refund.amount().currency() == asked.currency()) {
            if (refund.amount().compareTo(asked) != 0) {
                throw new CreditException.PayoutNotVerified(payoutRef, "the refund moved " + refund.amount()
                        + " but the request asks for " + asked);
            }
            return;
        }
        if (refund.actualEur() != null && asked.currency() == com.example.demo.shared.domain.money.Currency.EUR) {
            if (refund.actualEur().compareTo(asked) != 0) {
                throw new CreditException.PayoutNotVerified(payoutRef, "the refund's EUR cash was "
                        + refund.actualEur() + " but the request asks for " + asked);
            }
            return;
        }
        log.warn("Payout request {} approved against refund {} across currencies (refund {}, request {}) — "
                + "amount equality cannot be checked, proceeding on the operator's word",
                request.id(), payoutRef, refund.amount(), asked);
    }

    private CustomerCreditAccount require(UUID customerId) {
        return accounts.findByCustomerId(customerId)
                .orElseThrow(() -> new NoSuchElementException("customer " + customerId + " has no credit account"));
    }
}
