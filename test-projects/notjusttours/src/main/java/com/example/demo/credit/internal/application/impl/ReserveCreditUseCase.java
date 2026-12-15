package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.application.ReserveCredit;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.external.CurrencyGateway;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Put a hold on a customer's credit for one order.
 *
 * <p>Synchronous, and it has to be: checkout needs the figure to work out what to charge and to open the
 * payment session, in the same request. This is the one credit operation that cannot be an event.
 *
 * <p><strong>Re-entrant by design.</strong> Asking twice for the same order returns what already stands
 * rather than holding more — {@code InitiatePaymentUseCase} is deliberately safe to call again, and a
 * customer who reloads the payment page must not have their credit committed twice.
 */
@UseCase("creditReserveCreditUseCase")
class ReserveCreditUseCase implements ReserveCredit {

    private static final Logger log = LoggerFactory.getLogger(ReserveCreditUseCase.class);

    private final CustomerCreditAccountRepository accounts;
    private final CurrencyGateway currency;
    private final Clock clock;

    ReserveCreditUseCase(CustomerCreditAccountRepository accounts, CurrencyGateway currency, Clock clock) {
        this.accounts = accounts;
        this.currency = currency;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Money reserve(UUID customerId, UUID orderId, Money maxNeeded, Currency checkoutCurrency) {
        // Already holding? Report that, unchanged. The alternative — holding again — is how a reloaded
        // payment page spends a customer's credit twice for one order.
        List<CreditMovement> standing = accounts.standingHoldFor(orderId);
        if (!standing.isEmpty()) {
            // Only the lines taken in THIS currency. A hold is recorded in the currency the checkout ran in,
            // and Money refuses to add across currencies — so summing blindly would throw out of a customer's
            // payment page the moment an order's currency changed between two attempts. Unreachable today
            // (an order is frozen in the same transaction that takes the hold, and only a CHECKOUT order can
            // change currency) and one refactor away from not being.
            return standing.stream()
                    .map(CreditMovement::convertedAmount)
                    .filter(java.util.Objects::nonNull)
                    .filter(held -> held.currency() == checkoutCurrency)
                    .reduce(Money.zero(checkoutCurrency), Money::add);
        }

        Optional<CustomerCreditAccount> found = accounts.findByCustomerId(customerId);
        if (found.isEmpty()) {
            return Money.zero(checkoutCurrency);
        }
        CustomerCreditAccount account = found.get();

        CustomerCreditAccount.Hold hold = account.hold(orderId, maxNeeded,
                currency.ratesInto(checkoutCurrency), "HOLD:" + orderId, clock.instant(), null,
                "held for order " + orderId);

        if (!hold.skippedForMissingRate().isEmpty()) {
            // Somebody is holding money we cannot price today. Not fatal to this checkout — they pay the
            // rest — but it is a gap in the rate table that only shows up here.
            log.warn("Customer {} holds credit in {} and no rate into {} exists — those lots sat out order {}",
                    customerId, hold.skippedForMissingRate(), checkoutCurrency, orderId);
        }

        accounts.save(account);
        return hold.total();
    }
}
