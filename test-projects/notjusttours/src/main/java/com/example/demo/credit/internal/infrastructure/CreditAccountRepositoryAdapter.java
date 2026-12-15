package com.example.demo.credit.internal.infrastructure;

import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/**
 * The account port, over two Spring Data repositories.
 *
 * <p>Two, because the aggregate is stored in two shapes: the lots hang off the account and are written with
 * it, while the movements are an unbounded append-only log that must never be loaded to answer "what is the
 * balance". So the account carries its new movements on a transient queue and this drains them here, in the
 * same transaction that writes the lots.
 *
 * <p>That ordering is the whole point of the class. A lot moved without its movement is a position nothing can
 * prove; a movement written without its lot is a claim about money that did not move. Both go, or neither.
 */
@Repository
class CreditAccountRepositoryAdapter implements CustomerCreditAccountRepository {

    private final AccountJpa accounts;
    private final MovementJpa movements;
    private final AccountEventJpa accountEvents;

    CreditAccountRepositoryAdapter(AccountJpa accounts, MovementJpa movements, AccountEventJpa accountEvents) {
        this.accounts = accounts;
        this.movements = movements;
        this.accountEvents = accountEvents;
    }

    @Override
    public CustomerCreditAccount save(CustomerCreditAccount account) {
        CustomerCreditAccount saved = accounts.save(account);
        List<CreditMovement> queued = account.drainPendingMovements();
        if (!queued.isEmpty()) {
            movements.saveAll(queued);
        }
        return saved;
    }

    @Override
    public Optional<CustomerCreditAccount> findByCustomerId(UUID customerId) {
        return accounts.findByCustomerId(customerId);
    }

    @Override
    public List<CreditMovement> standingHoldFor(UUID orderId) {
        return movements.standingHoldFor(orderId);
    }

    @Override
    public Optional<CustomerCreditAccount> findById(UUID accountId) {
        return accounts.findById(accountId);
    }

    @Override
    public List<CreditMovement> releasedFor(UUID orderId) {
        return movements.releasedFor(orderId);
    }

    @Override
    public List<CreditMovement> spendFor(UUID orderId) {
        return movements.spendFor(orderId);
    }

    @Override
    public List<CreditMovement> reversalsFor(UUID orderId) {
        return movements.reversalsFor(orderId);
    }

    @Override
    public List<CreditMovement> movementsForAccount(UUID accountId, int limit) {
        return movements.findByAccountIdOrderByOccurredAtDesc(accountId, PageRequest.of(0, limit));
    }

    @Override
    public List<CreditMovement> movementsForLot(UUID lotId) {
        return movements.findByLotIdOrderByOccurredAtAsc(lotId);
    }

    @Override
    public List<CustomerCreditAccount> allAccounts() {
        return accounts.findAll();
    }

    @Override
    public boolean hasMovementWithKey(String idempotencyKey) {
        return movements.existsByIdempotencyKey(idempotencyKey);
    }

    @Override
    public boolean hasMovementWithKeyStarting(String prefix) {
        return movements.existsByIdempotencyKeyStartingWith(prefix);
    }

    @Override
    public List<UUID> customersWithExpiredGoodwill(Instant now) {
        return accounts.customersWithExpiredGoodwill(now);
    }

    @Override
    public com.example.demo.credit.internal.domain.CreditAccountEvent saveEvent(
            com.example.demo.credit.internal.domain.CreditAccountEvent event) {
        return accountEvents.save(event);
    }

    @Override
    public List<com.example.demo.credit.internal.domain.CreditAccountEvent> eventsForAccount(
            UUID accountId, int limit) {
        return accountEvents.findByAccountIdOrderByOccurredAtDesc(accountId, PageRequest.of(0, limit));
    }
}
