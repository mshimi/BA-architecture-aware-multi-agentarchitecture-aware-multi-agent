package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.application.UsableCreditPerCustomer;
import com.example.demo.credit.internal.domain.RateTable;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.capabilities.Spendable;
import com.example.demo.credit.internal.domain.capabilities.UsableCredit;
import com.example.demo.credit.internal.external.CurrencyGateway;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Works out what one customer can still spend.
 *
 * <p>Their grants, less what has been redeemed against them, less what is currently held for a checkout in
 * progress. The last of those is the part worth stating plainly: money promised to a basket somebody is
 * halfway through paying for is not spendable, and leaving it in would let the same credit cover two orders.
 *
 * <p>Grants keep their own currencies, so the sum is per currency first and converted only at the end — and
 * only because the caller asked for one figure to print. Conversion at read time invents a rate; the rates
 * that matter are the ones recorded when money is actually held.
 */
@UseCase
public class UsableCreditPerCustomerUseCase implements UsableCreditPerCustomer {

    private static final Logger log = LoggerFactory.getLogger(UsableCreditPerCustomerUseCase.class);

    private final CustomerCreditAccountRepository repository;
    private final CurrencyGateway currencyGateway;
    private final java.time.Clock clock;

    public UsableCreditPerCustomerUseCase(CustomerCreditAccountRepository repository,
            CurrencyGateway currencyGateway, java.time.Clock clock) {
        this.repository = repository;
        this.currencyGateway = currencyGateway;
        this.clock = clock;
    }


    @Override
    public Money getUsableCreditForCustomer(UUID customerId, Currency outputCurrency) {
        return getAccount(customerId)
                .map(account -> account.usableCreditAt(clock.instant()))
                .map(usable -> total(usable, outputCurrency))
                .orElseGet(() -> Money.zero(outputCurrency));
    }

    /**
     * Add the per-currency balances into the one figure the caller asked for.
     *
     * <p>This is the only place the account's currencies are allowed to meet, and it happens last on purpose:
     * the netting was done inside each currency, where it is exact, and only the answer is converted.
     *
     * <p><strong>Strict conversion.</strong> Best-effort would hand back an unconverted amount relabelled as
     * {@code outputCurrency} when a rate is missing — a customer holding EGP 2000 would be shown €2000 and
     * decide to spend against it. A missing rate is a configuration fault, and failing on it is a better
     * outcome than a balance inflated sixtyfold.
     */
    /**
     * What the customer holds, as one figure for display.
     *
     * <p>A currency with no rate is <strong>left out</strong> rather than thrown over. This read reaches the
     * order page, and the previous version let {@code CurrencyException.ExchangeRateRequired} travel all the
     * way out of it — so a rate the finance team had not entered yet would 500 a customer's checkout summary
     * instead of understating their balance by one currency.
     *
     * <p>Understating is the safe direction. The figure is for showing, never for promising: what can
     * actually be spent is settled when the money is held, at the rates recorded then.
     */
    private Money total(UsableCredit usable, Currency outputCurrency) {
        RateTable rates = currencyGateway.ratesInto(outputCurrency);
        BigDecimal total = BigDecimal.ZERO;
        for (Money amount : usable.available()) {
            BigDecimal rate = rates.rateFrom(amount.currency()).orElse(null);
            if (rate == null) {
                log.warn("No rate from {} into {} — that credit is left out of the displayed balance",
                        amount.currency(), outputCurrency);
                continue;
            }
            total = total.add(amount.amount().multiply(rate));
        }
        return Money.of(total, outputCurrency);
    }


    private Optional<Spendable> getAccount(UUID customerId){
        Optional<CustomerCreditAccount> customerAccount =  repository.findByCustomerId(customerId);
        return customerAccount.map(e -> (Spendable) e);
    }



}
