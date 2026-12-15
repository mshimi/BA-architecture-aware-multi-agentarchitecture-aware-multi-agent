package com.example.demo.credit;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * The credit module's public API — what other modules may ask of a customer's credit.
 *
 * <p>Replaces the old {@code CustomerCredits}, which was shaped around a credit per grant: it handed out
 * per-credit lines and left the caller to understand them. This port speaks only in totals and orders, which
 * is all cart ever wanted; which grants were drawn on, and in what order, is the account's own business.
 *
 * <p>Everything behind it is {@code internal} and unreachable from outside — the aggregate, its grants, its
 * holds and its refunds.
 */
public interface CustomerCreditAccount {

    /**
     * What the customer could spend right now, converted for display.
     *
     * <p>Their grants less what has been spent and less what is currently held for a checkout in progress —
     * so it answers "how much credit do I have", not "how much has ever been granted".
     *
     * <p><strong>The conversion is for showing, not for promising.</strong> Grants keep their own currencies,
     * and a customer holding EUR and EGP has two balances that cannot honestly be added; a single figure in
     * {@code outputCurrency} exists so a page can print one number. What is actually spendable at checkout is
     * settled when the money is held, at the rate recorded against each grant — which will not be this rate,
     * and is not meant to be.
     *
     * @return zero when there is nothing to spend, or no account at all — never null
     */
    Money getUsableCredit(UUID customerId, Currency outputCurrency);
}
