package com.example.demo.credit.internal.application.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.credit.internal.application.RefundOwedMoney;
import com.example.demo.credit.internal.domain.CreditLot;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.GrantSource;
import com.example.demo.credit.internal.domain.LotState;
import com.example.demo.credit.internal.domain.MovementKind;
import com.example.demo.credit.internal.domain.RateTable;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Where a refund lands.
 *
 * <p>The question these answer is not "did the customer get their money back" — that was never in doubt — but
 * <strong>what kind of money they got back</strong>. A gift that returns as an ordinary refund becomes cash
 * they can demand; a refund that returns as goodwill becomes money they can only spend. Both are wrong, and
 * neither is visible in a balance.
 *
 * <p>Driven through the real aggregate rather than hand-built movements: the spend these reverse has to be a
 * spend the module would actually have written, or the test proves nothing about the reversal.
 */
class RefundOwedMoneyUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID ORDER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    private final FakeAccounts accounts = new FakeAccounts();
    private final List<Object> published = new ArrayList<>();
    private final RefundOwedMoneyUseCase refunds =
            new RefundOwedMoneyUseCase(accounts, published::add, Clock.fixed(NOW, ZoneOffset.UTC), 365);

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private static RateTable eurOnly() {
        return new RateTable(Currency.EUR, Map.of(Currency.EUR, BigDecimal.ONE));
    }

    // ── the case the whole phase exists for ──────────────────────────────────────────────────

    @Test
    void aGiftThatHelpedPayForABookingComesBackAsAGift() {
        CustomerCreditAccount account = accounts.open();
        CreditLot gift = account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        CreditLot own = account.grant(eur("100.00"), GrantSource.CANCELLATION_REFUND, "BKG-1", null,
                "GRANT:own", NOW, null, "earlier cancellation");
        payWithCredit(account, eur("100.00"));   // goodwill goes first: 40 of the gift, 60 of their own money

        refunds.refund(new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, ORDER, "BKG-9",
                eur("100.00"), eur("100.00"), null, "booking cancelled"));

        CreditLot backFromGift = childOf(account, gift);
        assertThat(backFromGift.amount()).isEqualTo(eur("40.00"));
        assertThat(backFromGift.source()).isEqualTo(GrantSource.GOODWILL);
        assertThat(backFromGift.refundable()).isFalse();          // still a gift — not cash they can demand
        assertThat(backFromGift.expiresAt()).isEqualTo(NOW.plus(java.time.Duration.ofDays(365)));

        CreditLot backFromOwn = childOf(account, own);
        assertThat(backFromOwn.amount()).isEqualTo(eur("60.00"));
        assertThat(backFromOwn.source()).isEqualTo(GrantSource.CANCELLATION_REFUND);
        assertThat(backFromOwn.refundable()).isTrue();            // their own money, cashable, never expiring
        assertThat(backFromOwn.expiresAt()).isNull();

        // And nothing was minted out of thin air alongside it.
        assertThat(account.lots().stream().filter(CreditLot::isOriginalGrant)).hasSize(2);
    }

    @Test
    void aPartialRefundTakesAShareOfEveryLotItDrewOn() {
        CustomerCreditAccount account = accounts.open();
        CreditLot gift = account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        CreditLot own = account.grant(eur("100.00"), GrantSource.CANCELLATION_REFUND, "BKG-1", null,
                "GRANT:own", NOW, null, "earlier cancellation");
        payWithCredit(account, eur("100.00"));   // 40 gift + 60 own

        // Half the booking refunded — half of each lot's contribution, not the first lot in full.
        refunds.refund(new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, ORDER, "BKG-9",
                eur("50.00"), eur("50.00"), null, "half refunded"));

        assertThat(childOf(account, gift).amount()).isEqualTo(eur("20.00"));
        assertThat(childOf(account, own).amount()).isEqualTo(eur("30.00"));
    }

    @Test
    void whatWasPaidByCardComesBackAsRefundableCredit() {
        CustomerCreditAccount account = accounts.open();
        CreditLot gift = account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        payWithCredit(account, eur("40.00"));

        // Charged 100, of which 40 was the gift and 60 the card. All of it owed back.
        refunds.refund(new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, ORDER, "BKG-9",
                eur("100.00"), eur("40.00"), null, "booking cancelled"));

        assertThat(childOf(account, gift).source()).isEqualTo(GrantSource.GOODWILL);
        CreditLot fresh = account.lots().stream()
                .filter(CreditLot::isOriginalGrant)
                .filter(lot -> lot.source() == GrantSource.CANCELLATION_REFUND)
                .findFirst().orElseThrow();
        assertThat(fresh.amount()).isEqualTo(eur("60.00"));       // the card part, and only the card part
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("100.00"));
    }

    // ── what it refuses to do ────────────────────────────────────────────────────────────────

    @Test
    void theSameLotIsNeverAskedToGiveBackTwice() {
        CustomerCreditAccount account = accounts.open();
        CreditLot gift = account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        payWithCredit(account, eur("40.00"));

        // Two cancellations against the same order — one ride each, say — that together claim more credit
        // than the order ever spent. The lot gives back once; the second claim cannot be traced to it.
        refunds.refund(new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, ORDER, "BKG-9",
                eur("40.00"), eur("40.00"), null, "first ride cancelled"));
        refunds.refund(new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, ORDER, "BKG-9",
                eur("40.00"), eur("40.00"), null, "second ride cancelled"));

        CreditLot backFromGift = childOf(account, gift);
        assertThat(backFromGift.amount()).isEqualTo(eur("40.00"));   // the gift came back once
        // The second claim is credit that traces to no lot — it lands as EXPIRING GOODWILL (not cash the
        // customer can demand) and asks for a person, because either answer moves money on a judgment call.
        CreditLot residue = account.lots().stream()
                .filter(CreditLot::isOriginalGrant)
                .filter(lot -> lot.source() == GrantSource.GOODWILL)
                .findFirst().orElseThrow();
        assertThat(residue.amount()).isEqualTo(eur("40.00"));
        assertThat(residue.refundable()).isFalse();
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("80.00"));
        assertThat(published).anySatisfy(event -> assertThat(event)
                .isInstanceOfSatisfying(com.example.demo.credit.CreditEvent.OperatorReviewNeeded.class,
                        review -> assertThat(review.reason()).isEqualTo("untraceable-refund")));
    }

    @Test
    void aRedeliveredEventRefundsNothingTwice() {
        CustomerCreditAccount account = accounts.open();
        account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        payWithCredit(account, eur("40.00"));

        RefundOwedMoney.Owed owed = new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, ORDER, "BKG-9",
                eur("40.00"), eur("40.00"), null, "booking cancelled");
        refunds.refund(owed);
        refunds.refund(owed);   // Modulith redelivering, an operator retrying — both normal

        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("40.00"));
    }

    @Test
    void anUntraceableCreditShareComesBackAsGoodwillAndCallsForAPerson() {
        // A booking made before the order link was stored. The credit part cannot be put on a lot — and it
        // may have been a gift, so handing it back as cashable money would let goodwill be demanded in cash.
        // It lands as expiring goodwill, and the ops queue is asked to trace it by hand.
        CustomerCreditAccount account = accounts.open();
        account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        payWithCredit(account, eur("40.00"));

        refunds.refund(new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, null, "BKG-9",
                eur("40.00"), eur("40.00"), null, "booking cancelled"));

        CreditLot fresh = account.lots().stream()
                .filter(CreditLot::isOriginalGrant)
                .filter(lot -> lot.grantedAt().equals(NOW) && lot.source() == GrantSource.GOODWILL
                        && lot.bookingReference() != null)
                .findFirst().orElseThrow();
        assertThat(fresh.amount()).isEqualTo(eur("40.00"));       // the money still comes back...
        assertThat(fresh.refundable()).isFalse();                 // ...but spendable, not cashable
        assertThat(fresh.expiresAt()).isEqualTo(NOW.plus(java.time.Duration.ofDays(365)));
        assertThat(published).singleElement()
                .isInstanceOfSatisfying(com.example.demo.credit.CreditEvent.OperatorReviewNeeded.class,
                        review -> {
                            assertThat(review.reason()).isEqualTo("untraceable-refund");
                            assertThat(review.customerId()).isEqualTo(CUSTOMER);
                            assertThat(review.detail()).contains("BKG-9");
                        });
    }

    @Test
    void anUntraceableRefundRedeliveredGrantsItsGoodwillOnce() {
        // The widened idempotency gate: a refund that wrote ONLY the goodwill grant (no card share, no
        // reversal) must still read as settled when Modulith redelivers it.
        CustomerCreditAccount account = accounts.open();
        account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        payWithCredit(account, eur("40.00"));

        RefundOwedMoney.Owed owed = new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, null, "BKG-9",
                eur("40.00"), eur("40.00"), null, "booking cancelled");
        refunds.refund(owed);
        refunds.refund(owed);

        assertThat(account.lots().stream()
                .filter(CreditLot::isOriginalGrant)
                .filter(lot -> "BKG-9".equals(lot.bookingReference()))).hasSize(1);
    }

    @Test
    void aRefundLargerThanTheSpendReversesOnlyWhatWasSpent() {
        CustomerCreditAccount account = accounts.open();
        CreditLot gift = account.grant(eur("40.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86400),
                "GRANT:gift", NOW, ADMIN, "apology");
        payWithCredit(account, eur("40.00"));

        // Upstream says 60 of it was credit when only 40 ever was. The extra 20 is not a gift to give back.
        refunds.refund(new RefundOwedMoney.Owed(UUID.randomUUID(), CUSTOMER, ORDER, "BKG-9",
                eur("100.00"), eur("60.00"), null, "booking cancelled"));

        assertThat(childOf(account, gift).amount()).isEqualTo(eur("40.00"));
        // The card share (100 − 60) is cash; the unplaceable 20 of the credit claim is goodwill + review.
        CreditLot cardShare = account.lots().stream()
                .filter(CreditLot::isOriginalGrant)
                .filter(lot -> lot.source() == GrantSource.CANCELLATION_REFUND)
                .findFirst().orElseThrow();
        assertThat(cardShare.amount()).isEqualTo(eur("40.00"));
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("100.00"));
        assertThat(published).anySatisfy(event -> assertThat(event)
                .isInstanceOfSatisfying(com.example.demo.credit.CreditEvent.OperatorReviewNeeded.class,
                        review -> assertThat(review.reason()).isEqualTo("untraceable-refund")));
    }

    // ── helpers ──────────────────────────────────────────────────────────────────────────────

    /** Hold and then spend {@code amount} against {@code ORDER}, exactly as a paid checkout would. */
    private void payWithCredit(CustomerCreditAccount account, Money amount) {
        account.hold(ORDER, amount, eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");
        List<CreditMovement> holds = accounts.record(account.drainPendingMovements()).stream()
                .filter(m -> m.kind() == MovementKind.HOLD)
                .toList();
        account.spend(holds, null, "SPEND:" + ORDER, NOW, null, "order paid");
        accounts.record(account.drainPendingMovements());
    }

    /** The lot minted when {@code parent} gave money back. */
    private static CreditLot childOf(CustomerCreditAccount account, CreditLot parent) {
        return account.lots().stream()
                .filter(lot -> parent.id().equals(lot.derivedFrom()))
                .filter(lot -> lot.state() == LotState.OPEN)
                .reduce((first, second) -> second)   // the reversal, not the remainder that preceded it
                .orElseThrow(() -> new AssertionError("nothing came back onto lot " + parent.id()));
    }

    /** One account and its movement log, kept in memory. Saving drains the queue, as the adapter does. */
    private static final class FakeAccounts implements CustomerCreditAccountRepository {

        private CustomerCreditAccount account;
        private final List<CreditMovement> log = new ArrayList<>();

        CustomerCreditAccount open() {
            account = CustomerCreditAccount.open(UUID.randomUUID(), CUSTOMER);
            return account;
        }

        List<CreditMovement> record(List<CreditMovement> movements) {
            log.addAll(movements);
            return movements;
        }

        @Override
        public CustomerCreditAccount save(CustomerCreditAccount saved) {
            record(saved.drainPendingMovements());
            return saved;
        }

        @Override
        public Optional<CustomerCreditAccount> findByCustomerId(UUID customerId) {
            return Optional.ofNullable(account);
        }

        @Override
        public Optional<CustomerCreditAccount> findById(UUID accountId) {
            return Optional.ofNullable(account);
        }

        @Override
        public List<CreditMovement> standingHoldFor(UUID orderId) {
            return ofKind(MovementKind.HOLD, orderId);
        }

        @Override
        public List<CreditMovement> releasedFor(UUID orderId) {
            return ofKind(MovementKind.RELEASE, orderId);
        }

        @Override
        public List<CreditMovement> spendFor(UUID orderId) {
            return ofKind(MovementKind.SPEND, orderId);
        }

        @Override
        public List<CreditMovement> reversalsFor(UUID orderId) {
            return ofKind(MovementKind.REVERSAL, orderId);
        }

        @Override
        public List<CreditMovement> movementsForAccount(UUID accountId, int limit) {
            return log.stream().filter(m -> m.accountId().equals(accountId)).limit(limit).toList();
        }

        @Override
        public List<CreditMovement> movementsForLot(UUID lotId) {
            return log.stream().filter(m -> m.lotId().equals(lotId)).toList();
        }

        @Override
        public boolean hasMovementWithKey(String idempotencyKey) {
            return log.stream().anyMatch(m -> m.idempotencyKey().equals(idempotencyKey));
        }

        @Override
        public boolean hasMovementWithKeyStarting(String prefix) {
            return log.stream().anyMatch(m -> m.idempotencyKey().startsWith(prefix));
        }

        @Override
        public List<CustomerCreditAccount> allAccounts() {
            return account == null ? List.of() : List.of(account);
        }

        @Override
        public List<UUID> customersWithExpiredGoodwill(Instant now) {
            return List.of();
        }

        @Override
        public com.example.demo.credit.internal.domain.CreditAccountEvent saveEvent(
                com.example.demo.credit.internal.domain.CreditAccountEvent event) {
            accountEvents.add(event);
            return event;
        }

        @Override
        public List<com.example.demo.credit.internal.domain.CreditAccountEvent> eventsForAccount(
                UUID accountId, int limit) {
            return accountEvents.stream().filter(e -> e.accountId().equals(accountId)).limit(limit).toList();
        }

        private final List<com.example.demo.credit.internal.domain.CreditAccountEvent> accountEvents =
                new ArrayList<>();

        private List<CreditMovement> ofKind(MovementKind kind, UUID orderId) {
            return log.stream()
                    .filter(m -> m.kind() == kind && orderId.equals(m.claimId()))
                    .toList();
        }
    }
}
