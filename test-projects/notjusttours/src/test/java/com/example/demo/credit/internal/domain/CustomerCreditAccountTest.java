package com.example.demo.credit.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The ledger's rules, stated as behaviour a bank would expect.
 *
 * <p>These replace a suite that pinned the old arithmetic — including, explicitly, that an overdrawn currency
 * read as zero. That was the defect, so its tests went with it rather than being carried forward.
 */
class CustomerCreditAccountTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID ORDER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    private CustomerCreditAccount account() {
        return CustomerCreditAccount.open(UUID.randomUUID(), CUSTOMER);
    }

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private static Money egp(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EGP);
    }

    private static RateTable eurOnly() {
        return new RateTable(Currency.EUR, Map.of(Currency.EUR, BigDecimal.ONE));
    }

    private CreditLot grantRefund(CustomerCreditAccount account, Money amount, Instant at) {
        return account.grant(amount, GrantSource.CANCELLATION_REFUND, "BKG-1", null,
                "GRANT:" + UUID.randomUUID(), at, null, "cancelled");
    }

    private CreditLot grantGoodwill(CustomerCreditAccount account, Money amount, Instant expiry, Instant at) {
        return account.grant(amount, GrantSource.GOODWILL, null, expiry,
                "GRANT:" + UUID.randomUUID(), at, ADMIN, "apology");
    }

    /** The hold movements as the repository would hand them back. */
    private static List<CreditMovement> holdOf(CustomerCreditAccount account, CreditLot lot, Money amount) {
        return List.of(CreditMovement.of(account.id(), lot.id(), MovementKind.HOLD, amount, ORDER, null,
                "HOLD:" + ORDER + ":" + lot.id(), NOW, null, "checkout"));
    }

    // ── what a grant is ──────────────────────────────────────────────────────────────────────

    @Test
    void aGrantIsSpendableInItsOwnCurrency() {
        CustomerCreditAccount account = account();
        grantRefund(account, eur("50.00"), NOW);

        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("50.00"));
    }

    @Test
    void currenciesAreNeverSummedTogether() {
        CustomerCreditAccount account = account();
        grantRefund(account, eur("50.00"), NOW);
        grantRefund(account, egp("2000.00"), NOW);

        assertThat(account.usableCreditAt(NOW).available())
                .containsExactlyInAnyOrder(eur("50.00"), egp("2000.00"));
    }

    @Test
    void grantingTwiceWithOneKeyGrantsOnce() {
        CustomerCreditAccount account = account();
        CreditLot first = account.grant(eur("40.00"), GrantSource.CANCELLATION_REFUND, "BKG-9", null,
                "GRANT:owed-1", NOW, null, "cancelled");
        CreditLot again = account.grant(eur("40.00"), GrantSource.CANCELLATION_REFUND, "BKG-9", null,
                "GRANT:owed-1", NOW, null, "cancelled");

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("40.00"));
    }

    @Test
    void goodwillNeedsAnExpiryAndTheCustomersOwnMoneyMustNotHaveOne() {
        CustomerCreditAccount account = account();

        assertThatThrownBy(() -> account.grant(eur("10.00"), GrantSource.GOODWILL, null, null,
                "k1", NOW, ADMIN, "gift"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> account.grant(eur("10.00"), GrantSource.CANCELLATION_REFUND, "BKG-1",
                NOW.plus(30, ChronoUnit.DAYS), "k2", NOW, null, "cancelled"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── holding does not split ───────────────────────────────────────────────────────────────

    @Test
    void aHoldReducesWhatIsSpendableWithoutSplittingTheLot() {
        CustomerCreditAccount account = account();
        grantRefund(account, eur("50.00"), NOW);

        CustomerCreditAccount.Hold hold = account.hold(ORDER, eur("20.00"), eurOnly(),
                "HOLD:" + ORDER, NOW, null, "checkout");

        assertThat(hold.total()).isEqualTo(eur("20.00"));
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("30.00"));
        assertThat(account.lots()).hasSize(1);
        assertThat(account.lots().getFirst().state()).isEqualTo(LotState.OPEN);
    }

    @Test
    void holdingMoreThanExistsHoldsWhatThereIsRatherThanFailing() {
        CustomerCreditAccount account = account();
        grantRefund(account, eur("15.00"), NOW);

        CustomerCreditAccount.Hold hold = account.hold(ORDER, eur("100.00"), eurOnly(),
                "HOLD:" + ORDER, NOW, null, "checkout");

        assertThat(hold.total()).isEqualTo(eur("15.00"));
    }

    @Test
    void aSecondHoldForOneOrderIsRefusedRatherThanStacked() {
        CustomerCreditAccount account = account();
        grantRefund(account, eur("50.00"), NOW);
        account.hold(ORDER, eur("10.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");

        assertThatThrownBy(() -> account.hold(ORDER, eur("10.00"), eurOnly(),
                "HOLD:" + ORDER, NOW, null, "again"))
                .isInstanceOf(CreditException.AlreadyHeld.class);
    }

    @Test
    void aLotInACurrencyNoRateCoversIsSkippedRatherThanExploding() {
        CustomerCreditAccount account = account();
        grantRefund(account, egp("2000.00"), NOW);
        grantRefund(account, eur("10.00"), NOW);

        CustomerCreditAccount.Hold hold = account.hold(ORDER, eur("100.00"), eurOnly(),
                "HOLD:" + ORDER, NOW, null, "checkout");

        assertThat(hold.total()).isEqualTo(eur("10.00"));
        assertThat(hold.skippedForMissingRate()).containsExactly(Currency.EGP);
    }

    // ── spending splits ──────────────────────────────────────────────────────────────────────

    @Test
    void spendingPartOfALotSplitsItAndTheOldRowNamesItsFollower() {
        CustomerCreditAccount account = account();
        CreditLot original = grantRefund(account, eur("100.00"), NOW);
        account.hold(ORDER, eur("30.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");

        account.spend(holdOf(account, original, eur("30.00")), "BKG-2", "SPEND:" + ORDER, NOW, null, "paid");

        assertThat(original.state()).isEqualTo(LotState.SUPERSEDED);
        assertThat(original.supersededBy()).isNotNull();

        CreditLot remainder = account.lots().stream()
                .filter(lot -> lot.id().equals(original.supersededBy())).findFirst().orElseThrow();
        assertThat(remainder.amount()).isEqualTo(eur("70.00"));
        assertThat(remainder.derivedFrom()).isEqualTo(original.id());
        assertThat(remainder.originLotId()).isEqualTo(original.id());
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("70.00"));
    }

    @Test
    void spendingALotExactlyLeavesNoFollower() {
        CustomerCreditAccount account = account();
        CreditLot original = grantRefund(account, eur("30.00"), NOW);
        account.hold(ORDER, eur("30.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");

        account.spend(holdOf(account, original, eur("30.00")), "BKG-2", "SPEND:" + ORDER, NOW, null, "paid");

        assertThat(original.state()).isEqualTo(LotState.SPENT);
        assertThat(original.supersededBy()).isNull();
        assertThat(account.usableCreditAt(NOW).isEmpty()).isTrue();
    }

    @Test
    void aRemainderKeepsItsParentsNature() {
        CustomerCreditAccount account = account();
        Instant expiry = NOW.plus(90, ChronoUnit.DAYS);
        CreditLot gift = grantGoodwill(account, eur("100.00"), expiry, NOW);
        account.hold(ORDER, eur("40.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");

        account.spend(holdOf(account, gift, eur("40.00")), "BKG-3", "SPEND:" + ORDER, NOW, null, "paid");

        CreditLot remainder = account.lots().stream()
                .filter(lot -> lot.id().equals(gift.supersededBy())).findFirst().orElseThrow();
        assertThat(remainder.source()).isEqualTo(GrantSource.GOODWILL);
        assertThat(remainder.refundable()).isFalse();
        assertThat(remainder.expiresAt()).isEqualTo(expiry);
    }

    @Test
    void aRemainderIsNotAGrant() {
        CustomerCreditAccount account = account();
        CreditLot original = grantRefund(account, eur("100.00"), NOW);
        account.hold(ORDER, eur("30.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");
        account.spend(holdOf(account, original, eur("30.00")), "BKG-2", "SPEND:" + ORDER, NOW, null, "paid");

        // What was ever granted is the originals only — counting remainders would double the figure.
        Money granted = account.lots().stream().filter(CreditLot::isOriginalGrant)
                .map(CreditLot::amount).reduce(Money.zero(Currency.EUR), Money::add);
        assertThat(granted).isEqualTo(eur("100.00"));
    }

    // ── releasing ────────────────────────────────────────────────────────────────────────────

    @Test
    void releasingAHoldPutsTheMoneyBackAndLeavesNoSplit() {
        CustomerCreditAccount account = account();
        CreditLot original = grantRefund(account, eur("50.00"), NOW);
        account.hold(ORDER, eur("20.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");

        account.release(holdOf(account, original, eur("20.00")), "RELEASE:" + ORDER, NOW, null, "expired");

        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("50.00"));
        assertThat(account.lots()).hasSize(1);
        assertThat(original.state()).isEqualTo(LotState.OPEN);
    }

    // ── goodwill is different money ──────────────────────────────────────────────────────────

    @Test
    void goodwillIsSpentBeforeTheCustomersOwnMoney() {
        CustomerCreditAccount account = account();
        grantRefund(account, eur("50.00"), NOW);
        CreditLot gift = grantGoodwill(account, eur("50.00"), NOW.plus(30, ChronoUnit.DAYS), NOW);

        CustomerCreditAccount.Hold hold = account.hold(ORDER, eur("50.00"), eurOnly(),
                "HOLD:" + ORDER, NOW, null, "checkout");

        assertThat(hold.lines()).singleElement()
                .extracting(CustomerCreditAccount.Hold.Line::lotId).isEqualTo(gift.id());
    }

    @Test
    void goodwillLapsesAndTheCustomersOwnMoneyDoesNot() {
        CustomerCreditAccount account = account();
        grantRefund(account, eur("50.00"), NOW);
        grantGoodwill(account, eur("30.00"), NOW.plus(10, ChronoUnit.DAYS), NOW);

        Instant later = NOW.plus(20, ChronoUnit.DAYS);
        account.expireLotsAt(later, null);

        assertThat(account.usableCreditAt(later).availableIn(Currency.EUR)).isEqualTo(eur("50.00"));
    }

    @Test
    void goodwillCanNeverBeCashedOut() {
        CustomerCreditAccount account = account();
        CreditLot gift = grantGoodwill(account, eur("30.00"), NOW.plus(30, ChronoUnit.DAYS), NOW);

        assertThatThrownBy(gift::refundOut).isInstanceOf(CreditException.NotRefundable.class);
    }

    @Test
    void theCustomersOwnMoneyCanNeverBeExpired() {
        CustomerCreditAccount account = account();
        CreditLot refund = grantRefund(account, eur("30.00"), NOW);

        assertThatThrownBy(refund::expire).isInstanceOf(CreditException.NotExpirable.class);
    }

    @Test
    void aLotPromisedToALiveCheckoutIsNotExpiredUnderIt() {
        CustomerCreditAccount account = account();
        grantGoodwill(account, eur("30.00"), NOW.plus(10, ChronoUnit.DAYS), NOW);
        account.hold(ORDER, eur("30.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");

        account.expireLotsAt(NOW.plus(20, ChronoUnit.DAYS), null);

        assertThat(account.lots().getFirst().state()).isEqualTo(LotState.OPEN);
    }

    // ── reversal ─────────────────────────────────────────────────────────────────────────────

    @Test
    void reversingASpendThatDrewOnAGiftGivesBackAGift() {
        CustomerCreditAccount account = account();
        Instant expiry = NOW.plus(30, ChronoUnit.DAYS);
        CreditLot gift = grantGoodwill(account, eur("40.00"), expiry, NOW);
        account.hold(ORDER, eur("40.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");
        account.spend(holdOf(account, gift, eur("40.00")), "BKG-7", "SPEND:" + ORDER, NOW, null, "paid");

        Instant freshExpiry = NOW.plus(120, ChronoUnit.DAYS);
        account.reverseSpend(gift.id(), eur("40.00"), freshExpiry, ORDER, "BKG-7",
                "REVERSE:owed-9", NOW, null, "booking cancelled");

        CreditLot restored = account.lots().stream()
                .filter(lot -> gift.id().equals(lot.derivedFrom()))
                .findFirst().orElseThrow();
        assertThat(restored.source()).isEqualTo(GrantSource.GOODWILL);
        assertThat(restored.refundable()).isFalse();
        assertThat(restored.expiresAt()).isEqualTo(freshExpiry);
        assertThat(restored.originLotId()).isEqualTo(gift.id());
    }

    @Test
    void reversingIsIdempotent() {
        CustomerCreditAccount account = account();
        CreditLot lot = grantRefund(account, eur("40.00"), NOW);
        account.hold(ORDER, eur("40.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");
        account.spend(holdOf(account, lot, eur("40.00")), "BKG-7", "SPEND:" + ORDER, NOW, null, "paid");

        account.reverseSpend(lot.id(), eur("40.00"), null, ORDER, "BKG-7", "REVERSE:owed-1", NOW, null,
                "cancelled");
        account.reverseSpend(lot.id(), eur("40.00"), null, ORDER, "BKG-7", "REVERSE:owed-1", NOW, null,
                "cancelled");

        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("40.00"));
    }

    // ── cashing out ──────────────────────────────────────────────────────────────────────────

    @Test
    void aGiftCanNeverBeTurnedIntoCash() {
        CustomerCreditAccount account = account();
        CreditLot gift = grantGoodwill(account, eur("40.00"), NOW.plus(30, ChronoUnit.DAYS), NOW);

        assertThatThrownBy(() -> account.refundOut(gift.id(), "REFUND_OUT:" + gift.id(), NOW, ADMIN, "asked"))
                .isInstanceOf(CreditException.NotRefundable.class);
        assertThat(account.lots().getFirst().state()).isEqualTo(LotState.OPEN);
    }

    @Test
    void theirOwnMoneyCanBePaidBack() {
        CustomerCreditAccount account = account();
        CreditLot refund = grantRefund(account, eur("40.00"), NOW);

        Money paid = account.refundOut(refund.id(), "REFUND_OUT:" + refund.id(), NOW, ADMIN, "paid by re_123");

        assertThat(paid).isEqualTo(eur("40.00"));
        assertThat(refund.state()).isEqualTo(LotState.REFUNDED_OUT);
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("0.00"));
    }

    @Test
    void moneyPromisedToACheckoutIsNotAvailableToPayBack() {
        // It is committed to an order somebody is halfway through paying for. Paying it out would let the same
        // money cover a booking and leave the account at once.
        CustomerCreditAccount account = account();
        CreditLot refund = grantRefund(account, eur("40.00"), NOW);
        account.hold(ORDER, eur("10.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");

        assertThatThrownBy(() -> account.refundOut(refund.id(), "REFUND_OUT:" + refund.id(), NOW, ADMIN, "asked"))
                .isInstanceOf(CreditException.LotOverdrawn.class);
    }

    @Test
    void aLotIsPaidBackAtMostOnce() {
        CustomerCreditAccount account = account();
        CreditLot refund = grantRefund(account, eur("40.00"), NOW);

        account.refundOut(refund.id(), "REFUND_OUT:" + refund.id(), NOW, ADMIN, "paid by re_123");
        Money again = account.refundOut(refund.id(), "REFUND_OUT:" + refund.id(), NOW, ADMIN, "paid by re_123");

        assertThat(again).isEqualTo(eur("0.00"));
        assertThat(refund.state()).isEqualTo(LotState.REFUNDED_OUT);
    }

    // ── blocked ──────────────────────────────────────────────────────────────────────────────

    @Test
    void aBlockedAccountCannotSpendOrCashOut() {
        CustomerCreditAccount account = account();
        CreditLot lot = grantRefund(account, eur("50.00"), NOW);
        account.block(NOW);

        assertThat(account.usableCreditAt(NOW).isEmpty()).isTrue();
        assertThatThrownBy(() -> account.hold(ORDER, eur("10.00"), eurOnly(), "k", NOW, null, "x"))
                .isInstanceOf(CreditException.AccountBlocked.class);
        assertThatThrownBy(() -> account.refundOut(lot.id(), "REFUND_OUT:" + lot.id(), NOW, ADMIN, "paid"))
                .isInstanceOf(CreditException.AccountBlocked.class);
    }

    @Test
    void aBlockedAccountStillTakesMoneyItIsOwed() {
        // The freeze is about what the customer may DO with their money, not about whether we admit owing it.
        // Refusing meant a cancellation during a freeze threw out of an async listener and the debt landed
        // nowhere — the booking stayed cancelled and we kept both the money and the service.
        CustomerCreditAccount account = account();
        account.block(NOW);

        grantRefund(account, eur("50.00"), NOW);

        assertThat(account.lots()).hasSize(1);
        assertThat(account.usableCreditAt(NOW).isEmpty()).isTrue();   // recorded, and still unreachable

        account.unblock(NOW);
        assertThat(account.usableCreditAt(NOW).availableIn(Currency.EUR)).isEqualTo(eur("50.00"));
    }

    @Test
    void aRefundReachesTheLotsOfAFrozenAccount() {
        CustomerCreditAccount account = account();
        CreditLot gift = grantGoodwill(account, eur("40.00"), NOW.plus(30, ChronoUnit.DAYS), NOW);
        account.hold(ORDER, eur("40.00"), eurOnly(), "HOLD:" + ORDER, NOW, null, "checkout");
        account.spend(holdOf(account, gift, eur("40.00")), "BKG-7", "SPEND:" + ORDER, NOW, null, "paid");
        account.block(NOW);

        account.reverseSpend(gift.id(), eur("40.00"), NOW.plus(120, ChronoUnit.DAYS), ORDER, "BKG-7",
                "REVERSE:owed-3", NOW, null, "cancelled while frozen");

        CreditLot restored = account.lots().stream()
                .filter(lot -> gift.id().equals(lot.derivedFrom()))
                .findFirst().orElseThrow();
        assertThat(restored.source()).isEqualTo(GrantSource.GOODWILL);
        assertThat(account.usableCreditAt(NOW).isEmpty()).isTrue();   // theirs, and still frozen
    }

    // ── the freeze gives back the time it stole ──────────────────────────────────────────────

    @Test
    void unblockDefersOpenGoodwillExpiryByTheFrozenSpan() {
        CustomerCreditAccount account = account();
        Instant expiry = NOW.plus(30, ChronoUnit.DAYS);
        CreditLot gift = grantGoodwill(account, eur("40.00"), expiry, NOW);

        account.block(NOW.plus(5, ChronoUnit.DAYS));
        Instant lifted = NOW.plus(19, ChronoUnit.DAYS);   // frozen 14 days
        CustomerCreditAccount.Unfrozen unfrozen = account.unblock(lifted).orElseThrow();

        assertThat(unfrozen.blockedSince()).isEqualTo(NOW.plus(5, ChronoUnit.DAYS));
        assertThat(unfrozen.frozen()).isEqualTo(java.time.Duration.ofDays(14));
        assertThat(unfrozen.goodwillLotsDeferred()).isEqualTo(1);
        assertThat(lotById(account, gift.id()).expiresAt())
                .isEqualTo(expiry.plus(14, ChronoUnit.DAYS));
        assertThat(account.blockedAt()).isNull();
    }

    @Test
    void aLotAlreadyLapsedWhenTheFreezeBeganIsNotResurrected() {
        CustomerCreditAccount account = account();
        Instant expiry = NOW.plus(2, ChronoUnit.DAYS);
        CreditLot lapsed = grantGoodwill(account, eur("15.00"), expiry, NOW);

        account.block(NOW.plus(10, ChronoUnit.DAYS));    // the gift had already lapsed by then
        account.unblock(NOW.plus(40, ChronoUnit.DAYS));

        assertThat(lotById(account, lapsed.id()).expiresAt()).isEqualTo(expiry);   // unmoved
    }

    @Test
    void refundLotsHaveNoDateToMoveAndKeepNone() {
        CustomerCreditAccount account = account();
        CreditLot own = grantRefund(account, eur("50.00"), NOW);

        account.block(NOW.plus(1, ChronoUnit.DAYS));
        CustomerCreditAccount.Unfrozen unfrozen = account.unblock(NOW.plus(8, ChronoUnit.DAYS)).orElseThrow();

        assertThat(unfrozen.goodwillLotsDeferred()).isZero();
        assertThat(lotById(account, own.id()).expiresAt()).isNull();
    }

    @Test
    void doubleUnblockMovesNothingTwice() {
        CustomerCreditAccount account = account();
        Instant expiry = NOW.plus(30, ChronoUnit.DAYS);
        CreditLot gift = grantGoodwill(account, eur("40.00"), expiry, NOW);

        account.block(NOW.plus(1, ChronoUnit.DAYS));
        account.unblock(NOW.plus(3, ChronoUnit.DAYS));   // frozen 2 days, deferred once

        assertThat(account.unblock(NOW.plus(9, ChronoUnit.DAYS))).isEmpty();   // answered already
        assertThat(lotById(account, gift.id()).expiresAt())
                .isEqualTo(expiry.plus(2, ChronoUnit.DAYS));
    }

    @Test
    void doubleBlockKeepsTheOriginalFreezeStart() {
        CustomerCreditAccount account = account();
        Instant expiry = NOW.plus(30, ChronoUnit.DAYS);
        CreditLot gift = grantGoodwill(account, eur("40.00"), expiry, NOW);

        assertThat(account.block(NOW)).isTrue();
        assertThat(account.block(NOW.plus(6, ChronoUnit.DAYS))).isFalse();   // no re-stamp
        account.unblock(NOW.plus(10, ChronoUnit.DAYS));

        // The customer was locked out the full 10 days, not the 4 a re-stamp would have left.
        assertThat(lotById(account, gift.id()).expiresAt())
                .isEqualTo(expiry.plus(10, ChronoUnit.DAYS));
    }

    @Test
    void aLegacyFreezeWithNoStampUnblocksWithoutAShift() throws Exception {
        CustomerCreditAccount account = account();
        Instant expiry = NOW.plus(30, ChronoUnit.DAYS);
        CreditLot gift = grantGoodwill(account, eur("40.00"), expiry, NOW);
        account.block(NOW);

        // Accounts frozen before blocked_at existed carry a null stamp — simulated the only way possible.
        java.lang.reflect.Field blockedAt = CustomerCreditAccount.class.getDeclaredField("blockedAt");
        blockedAt.setAccessible(true);
        blockedAt.set(account, null);

        CustomerCreditAccount.Unfrozen unfrozen = account.unblock(NOW.plus(60, ChronoUnit.DAYS)).orElseThrow();

        assertThat(unfrozen.blockedSince()).isNull();
        assertThat(unfrozen.goodwillLotsDeferred()).isZero();
        assertThat(lotById(account, gift.id()).expiresAt()).isEqualTo(expiry);   // a guess would restate credit
    }

    private static CreditLot lotById(CustomerCreditAccount account, UUID lotId) {
        return account.lots().stream().filter(lot -> lot.id().equals(lotId)).findFirst().orElseThrow();
    }
}
