package com.example.demo.credit.internal.application;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * Works out what one customer can still spend.
 *
 * <p>The inside of {@link com.example.demo.credit.CustomerCreditAccount#getUsableCredit}. The port is what
 * other modules are allowed to ask; this is the module's own answer to it, and stays internal so the shape of
 * the calculation — grants, holds, spends, rates — never becomes anybody else's business.
 */
public interface UsableCreditPerCustomer {

    /**
     * What the customer can still spend, converted for display.
     *
     * <p>Their grants, less what has been redeemed against them, less what is currently held for a checkout in
     * progress. That last part is the one worth naming: money promised to a basket somebody is halfway
     * through paying for is not spendable, and counting it would let the same credit cover two orders.
     *
     * <p>The conversion is for showing, not for promising. Grants keep their own currencies, so a single
     * figure in {@code outputCurrency} is a printable number rather than a guarantee; what is actually
     * spendable is fixed when the money is held, at the rate recorded against each grant.
     *
     * @return zero when there is nothing to spend, or no account at all — never null
     */
    Money getUsableCreditForCustomer(UUID customerId, Currency outputCurrency);
}
