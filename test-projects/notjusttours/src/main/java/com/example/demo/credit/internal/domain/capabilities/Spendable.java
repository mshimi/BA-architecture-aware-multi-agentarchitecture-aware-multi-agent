package com.example.demo.credit.internal.domain.capabilities;

import java.time.Instant;

/**
 * Something money can be taken out of.
 *
 * <p>A capability rather than a type: it says what the holder can do, not what it is. The account implements
 * it, and a collaborator that only needs to spend depends on this instead of on the whole aggregate — so it
 * cannot reach the grants, the refund or the status while it is at it.
 *
 * <p>Narrow on purpose. The value of an interface here is everything it leaves out.
 */
public interface Spendable {



    /**
     * What can be taken out at {@code now} — one amount per currency.
     *
     * <p>Held, less spent, less promised to a checkout in progress, less anything that has lapsed by then.
     * Never null: an account with nothing in it, or one that is blocked, answers
     * {@link UsableCredit#noCredit()} rather than failing, so the caller need not know why there is nothing.
     *
     * <p><strong>The moment is the caller's.</strong> This used to have a no-argument twin that read
     * {@code Instant.now()} inside the aggregate — which contradicted the rule stated at the top of
     * {@code CustomerCreditAccount} (it never reads a clock) and made the one balance anybody actually called
     * the only one that could not be tested at a fixed moment.
     */
    UsableCredit usableCreditAt(Instant now);

}
