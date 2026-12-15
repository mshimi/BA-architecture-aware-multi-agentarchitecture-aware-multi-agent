package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.application.AdministerCredit;
import com.example.demo.credit.internal.domain.CreditAccountEvent;
import com.example.demo.credit.internal.domain.CreditException;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * The three things only a person does.
 *
 * <p>All three were commands on the aggregate that assigned nothing and had no caller — {@code
 * blockCreditAccount}, {@code requestRefund}, {@code recordRefund} — so an operator could call them, get a
 * 200, and change nothing. They are real now, and this is what reaches them.
 */
@UseCase("creditAdministerCreditUseCase")
class AdministerCreditUseCase implements AdministerCredit {

    private static final Logger log = LoggerFactory.getLogger(AdministerCreditUseCase.class);

    private final CustomerCreditAccountRepository accounts;
    private final com.example.demo.credit.internal.external.PaymentsGateway payments;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;

    AdministerCreditUseCase(CustomerCreditAccountRepository accounts,
            com.example.demo.credit.internal.external.PaymentsGateway payments, Clock clock,
            org.springframework.context.ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.payments = payments;
        this.clock = clock;
        this.events = events;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Keyed on the lot, not on the request: a lot is paid out at most once in its life, so a double-click
     * or a retried request cannot pay it twice however it is phrased. A second attempt does not answer 200 and
     * quietly do nothing, either — the lot is no longer open, so it refuses and the operator is told the payout
     * has already been made rather than left wondering whether theirs landed.
     *
     * <p><strong>The record follows the money.</strong> {@code payoutRef} must name a payment refund that was
     * actually made ({@code payment_refunds}, read through the gateway) — an invented reference used to buy a
     * 200 and a lot marked "paid" with no cash moved. Where the refund's currency is the lot's, the amounts
     * must agree exactly; a cross-currency payout is compared EUR-to-EUR where both sides state it, and
     * otherwise let through with a loud log — the lot has no payment session of its own, so currencies may
     * legitimately differ and only a human can price that.
     */
    @Override
    @Transactional
    public Money cashOut(UUID customerId, UUID lotId, String payoutRef, UUID by, String note) {
        if (payoutRef == null || payoutRef.isBlank()) {
            throw new IllegalArgumentException("a cash-out records how the money went back — name the payout");
        }
        CustomerCreditAccount account = require(customerId);
        verifyPayout(account, lotId, payoutRef.trim());
        String reason = note == null || note.isBlank()
                ? "cashed out — paid by " + payoutRef.trim()
                : "cashed out — paid by " + payoutRef.trim() + ": " + note.trim();
        java.time.Instant at = clock.instant();
        Money paid = account.refundOut(lotId, "REFUND_OUT:" + lotId, at, by, reason);
        accounts.save(account);
        events.publishEvent(new com.example.demo.credit.CreditEvent.CreditCashedOut(customerId, lotId,
                paid.amount().toPlainString() + " " + paid.currency(), payoutRef.trim(), by, at));
        return paid;
    }

    /** The refund behind {@code payoutRef} must exist and agree with the lot — see {@link #cashOut}. */
    private void verifyPayout(CustomerCreditAccount account, UUID lotId, String payoutRef) {
        com.example.demo.credit.internal.external.PaymentsGateway.Refund refund =
                payments.refundFor(payoutRef).orElseThrow(() -> new CreditException.PayoutNotVerified(
                        payoutRef, "no payment refund carries this reference"));
        Money lotAmount = account.lots().stream()
                .filter(lot -> lot.id().equals(lotId))
                .findFirst()
                .map(lot -> lot.amount())
                .orElse(null);
        if (lotAmount == null) {
            return; // no such lot — refundOut refuses with its own, more precise message
        }
        if (refund.amount() != null && refund.amount().currency() == lotAmount.currency()) {
            if (refund.amount().compareTo(lotAmount) != 0) {
                throw new CreditException.PayoutNotVerified(payoutRef, "the refund moved " + refund.amount()
                        + " but the lot holds " + lotAmount);
            }
            return;
        }
        if (refund.actualEur() != null && lotAmount.currency() == com.example.demo.shared.domain.money.Currency.EUR) {
            if (refund.actualEur().compareTo(lotAmount) != 0) {
                throw new CreditException.PayoutNotVerified(payoutRef, "the refund's EUR cash was "
                        + refund.actualEur() + " but the lot holds " + lotAmount);
            }
            return;
        }
        log.warn("Cash-out of lot {} against payout {} crosses currencies (refund {}, lot {}) — amount "
                + "equality cannot be checked, proceeding on the operator's word", lotId, payoutRef,
                refund.amount(), lotAmount);
    }

    /**
     * {@inheritDoc}
     *
     * <p>The freeze gets a ledger record of its own — a {@link CreditAccountEvent}, written in the same
     * transaction as the status flip. A movement could not carry it (a movement names a lot and moves money;
     * a freeze does neither), and before this the only record was the log line below: the status said
     * <em>that</em> the account was frozen, nothing said who, when, or why.
     *
     * <p>Idempotent: freezing a frozen account changes nothing and writes nothing — the original
     * {@code blockedAt} stands, or the time owed back on unblock would shrink with every double-click.
     */
    @Override
    @Transactional
    public void block(UUID customerId, UUID by, String reason) {
        CustomerCreditAccount account = require(customerId);
        java.time.Instant at = clock.instant();
        if (!account.block(at)) {
            return;
        }
        accounts.save(account);
        accounts.saveEvent(CreditAccountEvent.blocked(account.id(), at, by, reason));
        events.publishEvent(new com.example.demo.credit.CreditEvent.CreditAccountBlocked(customerId,
                reason, by, at));
        log.info("Credit account of customer {} blocked by {}: {}", customerId, by, reason);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Lifting the freeze also gives back the time it stole: the aggregate pushes every open, expiring,
     * not-already-lapsed goodwill lot out by the frozen span, and the UNBLOCK event's reason records what
     * that came to — so the statement can answer "why does my gift now lapse in November".
     */
    @Override
    @Transactional
    public void unblock(UUID customerId, UUID by, String reason) {
        CustomerCreditAccount account = require(customerId);
        java.time.Instant at = clock.instant();
        account.unblock(at).ifPresent(unfrozen -> {
            accounts.save(account);
            accounts.saveEvent(CreditAccountEvent.unblocked(account.id(), at, by,
                    withFreezeSummary(reason, unfrozen)));
            events.publishEvent(new com.example.demo.credit.CreditEvent.CreditAccountUnblocked(customerId,
                    reason, by, at));
            log.info("Credit account of customer {} unblocked by {}: {}", customerId, by, reason);
        });
    }

    /** The operator's note, extended with what the freeze came to — the event is the record, so it says. */
    private static String withFreezeSummary(String reason, CustomerCreditAccount.Unfrozen unfrozen) {
        String summary;
        if (unfrozen.blockedSince() == null) {
            summary = "frozen for an unknown span (blocked before the freeze was stamped) — no expiry moved";
        } else {
            long days = unfrozen.frozen().toDays();
            summary = "frozen " + days + " day(s)" + (unfrozen.goodwillLotsDeferred() == 0
                    ? " — no goodwill expiry to defer"
                    : " — goodwill expiry deferred on " + unfrozen.goodwillLotsDeferred() + " lot(s)");
        }
        return reason == null || reason.isBlank() ? summary : reason.trim() + " (" + summary + ")";
    }

    private CustomerCreditAccount require(UUID customerId) {
        return accounts.findByCustomerId(customerId)
                .orElseThrow(() -> new NoSuchElementException("customer " + customerId + " has no credit account"));
    }
}
