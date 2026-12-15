package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.application.RefundOwedMoney;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.GrantSource;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

/**
 * A refund, put back the way it was paid.
 *
 * <p>The part paid by card becomes a new refundable lot. The part paid with credit is <strong>reversed onto
 * the lots it came from</strong> — and that distinction is the whole point of this class.
 *
 * <h2>What minting a fresh lot would do</h2>
 *
 * Goodwill can be spent and never cashed out. If a €40 gift helps pay for a booking and the booking is
 * cancelled, handing the €40 back as an ordinary refund lot makes it refundable: the customer can now demand
 * in cash a gift we gave them, having bought nothing. It also resets an expiry they had nearly run out of.
 * That happened on every cancellation of a booking a gift helped pay for, silently, and nothing in the ledger
 * showed it — the new lot looked exactly like any other refund.
 *
 * <p>Reversing keeps the source, so goodwill returns as goodwill, and keeps the chain, so the row can be
 * traced back to the gift it came from.
 *
 * <h2>Both halves in one transaction</h2>
 *
 * The reversal and the grant commit together or not at all. Two calls would leave a gap in which a failure
 * either doubles the refund on retry or drops the half that had not run — and the caller is an async listener
 * that Modulith retries, so "the gap is small" is not an argument.
 *
 * <h2>What it cannot always do</h2>
 *
 * A reversal needs the spend it is undoing: the order it belonged to, the lot it came from, and the rate it
 * was taken at. Where that is missing — a booking older than the order link, an order whose spend predates the
 * ledger, a refund in a currency the spend was never denominated in — the credit part cannot be traced to a
 * lot, and it falls back to a fresh refundable lot with the reason logged. That is the old behaviour and its
 * flaw; it drains as those bookings complete, and it is never silent.
 */
@UseCase("creditRefundOwedMoneyUseCase")
class RefundOwedMoneyUseCase implements RefundOwedMoney {

    private static final Logger log = LoggerFactory.getLogger(RefundOwedMoneyUseCase.class);

    private final CustomerCreditAccountRepository accounts;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final Clock clock;
    private final int goodwillValidForDays;

    RefundOwedMoneyUseCase(CustomerCreditAccountRepository accounts,
            org.springframework.context.ApplicationEventPublisher events, Clock clock,
            @Value("${app.credit.goodwill-valid-for-days:365}") int goodwillValidForDays) {
        this.accounts = accounts;
        this.events = events;
        this.clock = clock;
        this.goodwillValidForDays = goodwillValidForDays;
    }

    @Override
    @Transactional
    public void refund(Owed owed) {
        // Both key families, because a refund that was entirely credit-funded writes no grant at all and one
        // that traced to no lot writes no reversal. Either answers "this debt has already been settled".
        // The grant check is a PREFIX check: a settled refund may have written GRANT:<owedId> (the card
        // share), GRANT:<owedId>:goodwill (the untraceable residue), or both — any of them means done.
        if (accounts.hasMovementWithKeyStarting(grantKey(owed))
                || accounts.hasMovementWithKeyStarting(reverseKeyPrefix(owed))) {
            return;
        }

        Instant now = clock.instant();
        CustomerCreditAccount account = accounts.findByCustomerId(owed.customerId())
                .orElseGet(() -> CustomerCreditAccount.open(Ids.newId(), owed.customerId()));

        Money credit = owed.ofWhichWasCredit();
        boolean creditFunded = credit != null && credit.isPositive();
        Money placed = !creditFunded
                ? Money.zero(owed.amount().currency())
                : reverseOntoFundingLots(account, owed, credit, now);

        // The CARD share is the customer's own money beyond question — it comes back as a refundable lot
        // that never expires. The credit share is only known to be theirs where it traced to the lots that
        // funded it (the reversal above, which keeps each lot's source).
        Money cardShare = creditFunded ? owed.amount().subtract(credit) : owed.amount();
        if (cardShare.isPositive()) {
            account.grant(cardShare, GrantSource.CANCELLATION_REFUND, owed.bookingReference(), null,
                    grantKey(owed), now, owed.by(), owed.reason());
        }

        // The UNTRACEABLE credit residue — spent as credit, but from lots nothing can name — used to land
        // as cashable money too, which silently turned a possible gift into cash. It lands as goodwill now:
        // spendable, expiring, never cashable — conservative in exactly the direction that mistake ran —
        // and a person is asked, because tracing by hand may well show it was the customer's own money.
        Money residue = creditFunded ? credit.subtract(placed) : Money.zero(owed.amount().currency());
        if (residue.isPositive()) {
            String why = (owed.reason() == null ? "" : owed.reason() + " — ")
                    + "credit share of the refund could not be traced to its funding lots; granted as "
                    + "expiring goodwill pending operator review (policy: untraceable-refund)";
            account.grant(residue, GrantSource.GOODWILL, owed.bookingReference(),
                    now.plus(goodwillValidForDays, ChronoUnit.DAYS),
                    grantKey(owed) + ":goodwill", now, owed.by(), why);
            String detail = "Refund " + owed.owedId() + " on " + owed.bookingReference() + ": " + residue
                    + " was paid with credit but could not be traced to the lots that funded it. It was "
                    + "granted as expiring goodwill. If manual tracing shows it was the customer's own "
                    + "money, re-grant it as a refundable lot.";
            log.warn(detail);
            events.publishEvent(new com.example.demo.credit.CreditEvent.OperatorReviewNeeded(
                    owed.customerId(), owed.orderId(), "untraceable-refund", detail, now));
        }
        accounts.save(account);
    }

    // ── the reversal ─────────────────────────────────────────────────────────────────────────

    /**
     * Put {@code credit} back onto the lots that funded this order, and answer how much actually landed.
     *
     * <p>Apportioned across the spends by what each contributed, so a refund of half the booking takes half of
     * each lot's share back — never the first lot in full. Which lot the money returns to decides whether it
     * can be cashed out, so "any lot will do" is not an option.
     */
    private Money reverseOntoFundingLots(CustomerCreditAccount account, Owed owed, Money credit, Instant now) {
        Money none = Money.zero(credit.currency());
        if (owed.orderId() == null) {
            log.info("Refund {} on {} cannot be traced to an order — {} of credit comes back as a fresh lot",
                    owed.owedId(), owed.bookingReference(), credit);
            return none;
        }

        List<CreditMovement> spends = accounts.spendFor(owed.orderId()).stream()
                .filter(m -> m.accountId().equals(account.id()))
                .filter(m -> spentInChargeCurrency(m, credit))
                .sorted(Comparator.comparing(CreditMovement::lotId))  // deterministic: the last one absorbs
                .toList();
        if (spends.isEmpty()) {
            log.info("Order {} has no traceable credit spend — {} on {} comes back as a fresh lot",
                    owed.orderId(), credit, owed.bookingReference());
            return none;
        }

        Map<UUID, Money> alreadyBack = reversedPerLot(owed.orderId());
        Money spentTotal = spends.stream().map(RefundOwedMoneyUseCase::inChargeCurrency)
                .reduce(Money.zero(credit.currency()), Money::add);
        if (!spentTotal.isPositive()) {
            return none;
        }
        // Never give back more than was taken, whatever fulfilment believes it owes. A refund larger than the
        // spend is upstream arithmetic gone wrong, and reversing it would invent credit out of a cancellation.
        Money toReturn = credit.compareTo(spentTotal) <= 0 ? credit : spentTotal;

        Money placed = none;
        Money assigned = none;
        Instant goodwillExpiry = now.plus(goodwillValidForDays, ChronoUnit.DAYS);
        List<String> capped = new ArrayList<>();

        for (int i = 0; i < spends.size(); i++) {
            CreditMovement spend = spends.get(i);
            Money share = i < spends.size() - 1
                    ? proportion(toReturn, inChargeCurrency(spend), spentTotal)
                    : toReturn.subtract(assigned);   // the last lot absorbs, so the shares sum exactly
            assigned = assigned.add(share);
            if (!share.isPositive()) {
                continue;
            }

            BigDecimal rate = spend.fxRate();
            Money inLot = intoLotCurrency(share, spend, rate);
            Money room = spend.amount().subtract(alreadyBack.getOrDefault(spend.lotId(),
                    Money.zero(spend.amount().currency())));
            if (inLot.compareTo(room) > 0) {
                // This lot has already given back everything it took — an earlier partial refund of the same
                // booking, or a rounding unit over. Whatever is left travels to the grant below rather than
                // being reversed onto a lot that never held it.
                capped.add(spend.lotId().toString());
                inLot = room;
            }
            if (!inLot.isPositive()) {
                continue;
            }

            account.reverseSpend(spend.lotId(), inLot, goodwillExpiry, owed.orderId(), owed.bookingReference(),
                    reverseKeyPrefix(owed) + ":" + spend.lotId(), now, owed.by(), owed.reason());
            placed = placed.add(backIntoChargeCurrency(inLot, share, rate));
        }

        if (!capped.isEmpty()) {
            log.info("Refund {} could not place all of {} — lot(s) {} had already given back what they took",
                    owed.owedId(), credit, capped);
        }
        return placed.compareTo(owed.amount()) <= 0 ? placed : owed.amount();
    }

    // ── arithmetic ───────────────────────────────────────────────────────────────────────────

    /**
     * Whether a spend can be measured against this refund at all.
     *
     * <p>The refund is stated in the currency the booking was charged in, which is the currency the checkout
     * ran in, which is what a spend's converted figure holds. A spend denominated in anything else cannot be
     * apportioned against it without inventing a rate here, months later — so it is left out and its share
     * comes back as a fresh lot instead.
     */
    private static boolean spentInChargeCurrency(CreditMovement spend, Money credit) {
        Money converted = spend.convertedAmount();
        return converted != null ? converted.currency() == credit.currency()
                : spend.amount().currency() == credit.currency();
    }

    /** What this spend took, in the currency the customer was charged. */
    private static Money inChargeCurrency(CreditMovement spend) {
        return spend.convertedAmount() != null ? spend.convertedAmount() : spend.amount();
    }

    /** {@code total × part / whole}, rounded to the currency. */
    private static Money proportion(Money total, Money part, Money whole) {
        return Money.of(total.amount().multiply(part.amount())
                .divide(whole.amount(), total.currency().fractionDigits(), RoundingMode.HALF_UP),
                total.currency());
    }

    /**
     * A share of the refund as the lot itself would count it.
     *
     * <p>At the rate <em>recorded on the spend</em>, never today's. The customer put 40 of that lot's money
     * in; 40 of that lot's money comes back. Reversing at a current rate would hand them an FX gain or dock
     * them a loss on a booking they cancelled, which is a trade nobody agreed to make.
     */
    private static Money intoLotCurrency(Money share, CreditMovement spend, BigDecimal rate) {
        if (rate == null || rate.compareTo(BigDecimal.ONE) == 0) {
            return Money.of(share.amount(), spend.amount().currency());
        }
        return Money.of(share.amount().divide(rate, spend.amount().currency().fractionDigits(),
                RoundingMode.HALF_UP), spend.amount().currency());
    }

    /** What landed, back in the charge currency — the capped figure, so the grant covers the difference. */
    private static Money backIntoChargeCurrency(Money inLot, Money share, BigDecimal rate) {
        if (rate == null || rate.compareTo(BigDecimal.ONE) == 0) {
            return Money.of(inLot.amount(), share.currency());
        }
        return Money.of(inLot.amount().multiply(rate)
                .setScale(share.currency().fractionDigits(), RoundingMode.HALF_UP), share.currency());
    }

    /** How much of each lot's spend has already come back, from an earlier partial refund of the same order. */
    private Map<UUID, Money> reversedPerLot(UUID orderId) {
        Map<UUID, Money> back = new HashMap<>();
        for (CreditMovement reversal : accounts.reversalsFor(orderId)) {
            back.merge(reversal.lotId(), reversal.amount(), Money::add);
        }
        return back;
    }

    private static String grantKey(Owed owed) {
        return "GRANT:" + owed.owedId();
    }

    private static String reverseKeyPrefix(Owed owed) {
        return "REVERSE:" + owed.owedId();
    }
}
