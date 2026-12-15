package com.example.demo.credit.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The domain's door to stored accounts — a port, implemented by {@code infrastructure}.
 *
 * <p>It has a {@code save}. The version this replaces did not, which meant nothing in the module could
 * persist an account: the whole write side was unreachable, and the four commands on the aggregate were
 * no-ops because there was nowhere for their effect to go.
 */
public interface CustomerCreditAccountRepository {

    /** Store the account, its lots, and the movements it has queued — all in one transaction. */
    CustomerCreditAccount save(CustomerCreditAccount account);

    Optional<CustomerCreditAccount> findByCustomerId(UUID customerId);

    Optional<CustomerCreditAccount> findById(UUID accountId);

    /**
     * What one order currently holds, as the movements that took it.
     *
     * <p>Read back rather than re-derived: which lot was promised what is a fact already recorded, and
     * recomputing it from the lots as they stand now would give a different answer once the account has moved
     * on. Returns empty when the order holds nothing — the ordinary case for an order that used no credit.
     */
    List<CreditMovement> standingHoldFor(UUID orderId);

    /**
     * What one order had released back to it.
     *
     * <p>Asked when an order turns out to be paid after its hold was already given back — which happens,
     * because reconciliation deliberately honours expired orders.
     */
    List<CreditMovement> releasedFor(UUID orderId);

    /** What one order actually spent — for reversing it later. */
    List<CreditMovement> spendFor(UUID orderId);

    /** What one order has already had put back, so the same spend is never reversed twice. */
    List<CreditMovement> reversalsFor(UUID orderId);

    /** Whether an act with this key has already been recorded. The idempotency check. */
    boolean hasMovementWithKey(String idempotencyKey);

    /**
     * Whether any act in a key <em>family</em> has been recorded.
     *
     * <p>An act that touches several lots writes one movement per lot, each keyed with the lot appended, so
     * the bare key never matches anything. The family does — {@code REVERSE:<owedId>} answers "has this debt
     * already been put back", however many lots it took.
     */
    boolean hasMovementWithKeyStarting(String prefix);

    /**
     * One account's most recent movements, newest first — the statement's page.
     *
     * <p>Bounded by the caller, always. The log grows for the life of a customer and nothing on a screen may
     * ask for all of it; that is the same reason movements are not mapped as a collection on the account.
     */
    List<CreditMovement> movementsForAccount(UUID accountId, int limit);

    /** Every movement that named one lot, oldest first — what the reconciliation job replays. */
    List<CreditMovement> movementsForLot(UUID lotId);

    /** Every account, for the reconciliation sweep. Read-only, and the only thing that walks them all. */
    List<CustomerCreditAccount> allAccounts();

    /** Accounts holding goodwill that has lapsed by {@code now} — the expiry sweep's work list. */
    List<UUID> customersWithExpiredGoodwill(java.time.Instant now);

    /** Record one account-level act — a freeze or its lifting. Append-only, like the ledger. */
    CreditAccountEvent saveEvent(CreditAccountEvent event);

    /** One account's most recent account-level acts, newest first — bounded, like the movement page. */
    List<CreditAccountEvent> eventsForAccount(UUID accountId, int limit);
}
