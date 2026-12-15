package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.application.GrantCredit;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.GrantSource;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

/**
 * Money onto an account.
 *
 * <p>Two things it owns that the aggregate deliberately does not: the clock, and the expiry date.
 *
 * <p><strong>The expiry is computed here and then stored.</strong> Goodwill lapses after a configured period;
 * a cancellation refund never does, because it is the customer's own money coming back and expiring it would
 * be keeping what they paid us. Computing it at grant time and freezing it means changing the config later
 * never restates credit somebody already holds — a customer who was promised a year does not lose three
 * months because an operator edited a property.
 */
@UseCase("creditGrantCreditUseCase")
class GrantCreditUseCase implements GrantCredit {

    private final CustomerCreditAccountRepository accounts;
    private final Clock clock;
    private final int goodwillValidForDays;
    private final org.springframework.context.ApplicationEventPublisher events;

    GrantCreditUseCase(CustomerCreditAccountRepository accounts, Clock clock,
            @Value("${app.credit.goodwill-valid-for-days:365}") int goodwillValidForDays,
            org.springframework.context.ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.clock = clock;
        this.goodwillValidForDays = goodwillValidForDays;
        this.events = events;
    }

    @Override
    @Transactional
    public void grant(UUID customerId, Money amount, GrantSource source, String bookingReference,
            String idempotencyKey, UUID grantedBy, String reason) {
        // Checked before the account is even loaded: a redelivered event should cost one indexed read, not a
        // full aggregate hydration and an optimistic-lock round trip.
        if (accounts.hasMovementWithKey(idempotencyKey)) {
            return;
        }
        Instant now = clock.instant();
        CustomerCreditAccount account = accounts.findByCustomerId(customerId)
                .orElseGet(() -> CustomerCreditAccount.open(Ids.newId(), customerId));

        account.grant(amount, source, bookingReference, expiryFor(source, now), idempotencyKey, now,
                grantedBy, reason);
        accounts.save(account);

        // Operator goodwill announces itself for the audit trail; system grants (refunds, regrants) stay
        // silent — the movement log is their record and nobody privileged acted.
        if (source == GrantSource.GOODWILL && grantedBy != null) {
            events.publishEvent(new com.example.demo.credit.CreditEvent.CreditGranted(customerId,
                    amount.amount().toPlainString() + " " + amount.currency(), reason, grantedBy, now));
        }
    }

    /** Goodwill gets a date; the customer's own money never does. */
    private Instant expiryFor(GrantSource source, Instant now) {
        return source.expires() ? now.plus(goodwillValidForDays, ChronoUnit.DAYS) : null;
    }
}
