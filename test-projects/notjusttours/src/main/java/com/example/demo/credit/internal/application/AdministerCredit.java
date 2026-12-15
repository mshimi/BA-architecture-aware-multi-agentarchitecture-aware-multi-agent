package com.example.demo.credit.internal.application;

import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/** What a person may do to a credit account that the system never does on its own. */
public interface AdministerCredit {

    /**
     * Pay one lot back to the customer in money.
     *
     * <p>Refused for goodwill — a gift is spendable with us and nothing else — and for a lot any of which is
     * promised to a checkout in flight.
     *
     * <p><strong>Records the decision; does not move the money.</strong> A lot has no payment session of its
     * own (it may be the residue of three cancellations across two orders), so there is nothing here to refund
     * against. {@code payoutRef} is how the money actually went back, and it is required: the ledger says a
     * lot was paid out only after somebody paid it out.
     *
     * @return what was paid
     */
    Money cashOut(UUID customerId, UUID lotId, String payoutRef, UUID by, String note);

    /** Freeze an account — nothing moves in or out, and the balance reads as nothing spendable. */
    void block(UUID customerId, UUID by, String reason);

    /** Let it move again. */
    void unblock(UUID customerId, UUID by, String reason);
}
