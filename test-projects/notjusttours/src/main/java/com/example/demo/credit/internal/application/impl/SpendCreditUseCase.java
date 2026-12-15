package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.application.SpendCredit;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settling a hold, one way or the other.
 *
 * <p>Both methods start by reading what the order actually holds rather than being told. That is what makes
 * them safe to call for <em>any</em> order: one that used no credit holds nothing, both methods do nothing,
 * and neither the caller nor the event has to know which orders used credit.
 */
@UseCase("creditSpendCreditUseCase")
class SpendCreditUseCase implements SpendCredit {

    private static final Logger log = LoggerFactory.getLogger(SpendCreditUseCase.class);

    private final CustomerCreditAccountRepository accounts;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final Clock clock;

    SpendCreditUseCase(CustomerCreditAccountRepository accounts,
            org.springframework.context.ApplicationEventPublisher events, Clock clock) {
        this.accounts = accounts;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void spendFor(UUID orderId, String bookingReference) {
        List<CreditMovement> standing = accounts.standingHoldFor(orderId);
        if (standing.isEmpty()) {
            // Either the order used no credit at all, or its hold was already released. Both are ordinary.
            warnIfPaidAfterRelease(orderId);
            return;
        }
        accountOf(standing).ifPresent(account -> {
            account.spend(standing, bookingReference, "SPEND:" + orderId, clock.instant(), null,
                    "order " + orderId + " paid");
            accounts.save(account);
        });
    }

    @Override
    @Transactional
    public void releaseFor(UUID orderId, String why) {
        List<CreditMovement> standing = accounts.standingHoldFor(orderId);
        if (standing.isEmpty()) {
            return;
        }
        accountOf(standing).ifPresent(account -> {
            account.release(standing, "RELEASE:" + orderId, clock.instant(), null, why);
            accounts.save(account);
        });
    }

    /**
     * The order was paid <em>after</em> its hold had already gone back.
     *
     * <p>Not hypothetical: {@code reconcilePaid} deliberately honours orders that had expired or failed, so
     * the sequence is real — the order expires, the credit is released, the customer spends it on something
     * else, and only then does Stripe report the session paid.
     *
     * <p>Deliberately not corrected automatically. Re-taking the money could overdraw a customer who has
     * since spent it, and quietly doing nothing hands them a discount nobody granted. Neither is a decision
     * this class should make on its own, so it says so loudly and leaves it to a person. The alternative
     * considered — recording a shortfall on the ledger — is real work rather than a log line, and belongs
     * with the admin surface that would have to act on it.
     */
    private void warnIfPaidAfterRelease(UUID orderId) {
        List<CreditMovement> released = accounts.releasedFor(orderId);
        if (released.isEmpty()) {
            return; // the order simply never used credit
        }
        // Summed over movement.amount(), per lot currency: a RELEASE carries no convertedAmount (nothing
        // was converted when the promise was given back), so the old sum over convertedAmount was always
        // null and the warning read "null went back to the customer" — a figure nobody could act on.
        java.util.Map<com.example.demo.shared.domain.money.Currency, Money> returned = new java.util.LinkedHashMap<>();
        for (CreditMovement movement : released) {
            returned.merge(movement.amount().currency(), movement.amount(), Money::add);
        }
        String figures = returned.values().stream().map(Money::toString)
                .collect(java.util.stream.Collectors.joining(" + "));
        String detail = "Order " + orderId + " was paid after its credit hold had been released — " + figures
                + " went back to the customer and the order was then reconciled as paid. The money may since "
                + "have been spent elsewhere; re-take or forgive is an operator's decision.";
        log.warn(detail);
        // Beside the warn — a log line nobody watches is not an ops queue. The admin notification listener
        // turns this into the same PAYMENT_MISMATCH queue the payment module's unreconciled charges land in.
        UUID customerId = accountOf(released).map(CustomerCreditAccount::customerId).orElse(null);
        events.publishEvent(new com.example.demo.credit.CreditEvent.OperatorReviewNeeded(
                customerId, orderId, "paid-after-release", detail, clock.instant()));
    }

    private Optional<CustomerCreditAccount> accountOf(List<CreditMovement> movements) {
        return accounts.findById(movements.getFirst().accountId());
    }
}
