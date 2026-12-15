package com.example.demo.credit.internal.queries;

import com.example.demo.credit.internal.application.UsableCreditPerCustomer;
import com.example.demo.credit.internal.domain.CreditLot;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.CustomerCreditAccountStatus;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the statement.
 *
 * <p>Read-only, and deliberately the only place that walks the movement log for a screen. The log is
 * unbounded — it grows for the life of a customer — so it is asked for a page of the most recent entries and
 * never for all of them. That limit is the reason the lots are mapped on the aggregate and the movements are
 * not.
 *
 * <p>The balances come from the account as it stands, not from replaying the log. Replaying would give the
 * same answer when everything is right and a different one when it is not, and a statement that quietly
 * disagrees with the balance the customer was shown at checkout is worse than either number alone. Proving
 * the two agree is a job, not a page — {@code ReconcileCreditJob} does it nightly and shouts when they drift.
 */
@Component
public class CreditStatementReader {

    /** Enough for a year of an active customer's activity, bounded so one page can never scan the log. */
    private static final int DEFAULT_ENTRIES = 100;

    private final CustomerCreditAccountRepository accounts;
    private final UsableCreditPerCustomer usable;
    private final Clock clock;

    CreditStatementReader(CustomerCreditAccountRepository accounts, UsableCreditPerCustomer usable, Clock clock) {
        this.accounts = accounts;
        this.usable = usable;
        this.clock = clock;
    }

    /** One customer's statement as the OPERATOR sees it — including the freeze history and its reasons. */
    @Transactional(readOnly = true)
    public CreditStatementView forCustomer(java.util.UUID customerId, Currency display) {
        return statement(customerId, display, true);
    }

    /**
     * The same statement for the customer's own eyes. The freeze rows stay out: their reasons are an
     * operator's notes ("fraud review — case …"), written for the office and not for the person they are
     * about. The {@code blocked} flag and {@code blockedSince} still say everything the customer may know.
     */
    @Transactional(readOnly = true)
    public CreditStatementView forOwner(java.util.UUID customerId, Currency display) {
        return statement(customerId, display, false);
    }

    private CreditStatementView statement(java.util.UUID customerId, Currency display,
            boolean withAccountEvents) {
        return accounts.findByCustomerId(customerId)
                .map(account -> statement(account, customerId, display, withAccountEvents))
                .orElseGet(() -> new CreditStatementView(List.of(), money(Money.zero(display)), false,
                        null, List.of(), List.of()));
    }

    private CreditStatementView statement(CustomerCreditAccount account, java.util.UUID customerId,
            Currency display, boolean withAccountEvents) {
        Instant now = clock.instant();
        List<CreditStatementView.LotView> lots = account.lots().stream()
                .sorted(CustomerCreditAccount.byAge().reversed())
                .map(CreditStatementReader::lot)
                .toList();
        // The freezes ride in the same history as the money: an operator reading "why could this customer
        // not spend in March" finds the BLOCK entry between the movements it explains, not on another page.
        List<CreditStatementView.EntryView> entries = java.util.stream.Stream.concat(
                        accounts.movementsForAccount(account.id(), DEFAULT_ENTRIES).stream()
                                .map(CreditStatementReader::entry),
                        (withAccountEvents
                                ? accounts.eventsForAccount(account.id(), DEFAULT_ENTRIES).stream()
                                : java.util.stream.Stream.<com.example.demo.credit.internal.domain.CreditAccountEvent>empty())
                                .map(CreditStatementReader::entry))
                .sorted(java.util.Comparator.comparing(CreditStatementView.EntryView::at).reversed())
                .toList();
        return new CreditStatementView(
                account.usableCreditAt(now).available().stream().map(CreditStatementReader::money).toList(),
                money(usable.getUsableCreditForCustomer(customerId, display)),
                account.status() == CustomerCreditAccountStatus.BLOCKED,
                account.blockedAt(),
                lots, entries);
    }

    /** An account-level act as a history row — no money moved, so the amount is deliberately absent. */
    private static CreditStatementView.EntryView entry(
            com.example.demo.credit.internal.domain.CreditAccountEvent event) {
        return new CreditStatementView.EntryView(event.occurredAt(), event.kind().name(), null, null,
                null, event.reason());
    }

    private static CreditStatementView.LotView lot(CreditLot lot) {
        return new CreditStatementView.LotView(lot.id(), money(lot.amount()), money(lot.held()),
                lot.source().name(), lot.state().name(), lot.refundable(), lot.expiresAt(),
                lot.bookingReference(), lot.grantedAt(), !lot.isOriginalGrant());
    }

    private static CreditStatementView.EntryView entry(CreditMovement movement) {
        return new CreditStatementView.EntryView(movement.occurredAt(), movement.kind().name(),
                money(movement.amount()), money(movement.convertedAmount()), movement.bookingReference(),
                movement.reason());
    }

    private static CreditStatementView.MoneyView money(Money amount) {
        return amount == null ? null
                : new CreditStatementView.MoneyView(amount.amount(), amount.currency().name());
    }
}
