package com.example.demo.credit.internal.domain.capabilities;

import com.example.demo.credit.internal.domain.CreditLot;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a customer can spend right now, per currency.
 *
 * <p>Per currency and never summed into one number, because credit in EUR and credit in EGP are two balances.
 * Turning them into one requires a rate, and a rate is a fact about today rather than about the money — so a
 * total is something a caller asks for, at a stated rate, for display. It is not what the account knows.
 *
 * <h2>What changed, and why it matters</h2>
 *
 * The version this replaces summed every grant, subtracted every hold and every spend, and then dropped any
 * currency whose result was not positive. Three things followed, and all three were bugs:
 *
 * <ul>
 *   <li>A customer overdrawn by forty and a customer with exactly nothing read <strong>identically</strong>.
 *       The negative — the one state that should scream — was the one it hid.</li>
 *   <li>Nothing could say <em>which</em> money was wrong, because a hold did not record the grant it drew on.</li>
 *   <li>It depended on a {@code @SQLRestriction} on a collection to exclude released holds. An invariant
 *       enforced by an annotation on a mapping is one refactor away from being gone.</li>
 * </ul>
 *
 * <p>Now it is a sum of lot amounts, each of which a database constraint keeps positive, less what is already
 * promised. There is no negative to hide and no filter carrying meaning.
 */
public final class UsableCredit {

    private final Map<Currency, Money> amounts;

    private UsableCredit(Map<Currency, Money> amounts) {
        this.amounts = amounts;
    }

    /**
     * Add up what is free across {@code lots}, grouped by their own currencies.
     *
     * <p>The caller decides which lots qualify — open, unlapsed, unblocked. This does arithmetic and makes no
     * judgements about eligibility, which is what keeps the rules in one place instead of two.
     */
    public static UsableCredit of(List<CreditLot> lots) {
        Map<Currency, Money> byCurrency = new LinkedHashMap<>();
        if (lots != null) {
            for (CreditLot lot : lots) {
                if (lot == null) {
                    continue;
                }
                Money free = lot.free();
                if (free.isPositive()) {
                    byCurrency.merge(free.currency(), free, Money::add);
                }
            }
        }
        return new UsableCredit(byCurrency);
    }

    /** Nothing to spend — a blocked account, or one that was never granted anything. */
    public static UsableCredit noCredit() {
        return new UsableCredit(Map.of());
    }

    /** What is free in {@code currency} — zero rather than absent, so callers need not branch. */
    public Money availableIn(Currency currency) {
        Money amount = amounts.get(currency);
        return amount == null ? Money.zero(currency) : amount;
    }

    /** Every currency the customer holds something in. Unmodifiable. */
    public List<Money> available() {
        return List.copyOf(amounts.values());
    }

    public boolean isEmpty() {
        return amounts.isEmpty();
    }
}
