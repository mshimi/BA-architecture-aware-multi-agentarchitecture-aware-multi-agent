package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How the customer funded this booking — frozen at payment and never touched again.
 *
 * <p>Two figures and one question: <em>what fraction of this booking was paid with store credit?</em> A
 * booking charged 100 of which 40 was credit is 40% credit-funded, and stays 40% credit-funded for the rest of
 * its life no matter how its sales are later restated.
 *
 * <h2>Why it has to be frozen</h2>
 *
 * Because the lots cannot be asked. By the time a booking is cancelled — months later — the lots that funded
 * it have been split, superseded, expired and re-split; the chain still exists, but "how much of BKG-123 was a
 * gift" is not a question the current lots can answer. Whereas here it is two numbers written once.
 *
 * <p>And it decides where a refund lands. A cancellation of a booking a goodwill gift helped pay for must put
 * that part back as goodwill — still non-refundable, still expiring. Without this, every such cancellation
 * minted a fresh refundable lot and quietly turned a gift into money the customer could demand back.
 *
 * <h2>Why a ratio, not an amount</h2>
 *
 * {@link #shareOf} works from the proportion rather than subtracting a frozen figure, and that is what lets it
 * answer in <em>any</em> currency: a fraction is dimensionless. A ride refunding in a currency other than the
 * one charged still has a credit portion, and it is the same 40%. Subtracting a frozen amount would have
 * needed an exchange rate here, in the entity, at a moment that has nothing to do with rates.
 *
 * <p>It also survives partial refunds without bookkeeping. Three refunds of a third each carry a third of the
 * credit each; nothing has to remember how much has already gone back. What stops the credit module taking
 * back more than it gave is the ledger's own idempotency and the lots' balances — not a counter here.
 *
 * <p>Default column names — the embedding site overrides them.
 */
@Embeddable
public class CreditFunding {

    /** The currency the booking was charged in. Both figures below are in it. */
    @Enumerated(EnumType.STRING)
    @Column(name = "funding_currency", length = 3)
    private Currency currency;

    /** What the customer was charged for this booking at the moment it was paid. */
    @Column(name = "funding_charged", precision = 19, scale = 4)
    private BigDecimal charged;

    /** How much of {@link #charged} came off their credit balance rather than a card. */
    @Column(name = "funding_credit", precision = 19, scale = 4)
    private BigDecimal credit;

    /**
     * The part of {@code owed} that was originally paid in credit — {@code owed × credit / charged}, rounded
     * to {@code owed}'s currency and never more than {@code owed} itself.
     *
     * <p>Rounds half up, which over a run of small refunds can hand back a rounding unit more credit than was
     * spent. The ledger refuses to over-reverse a lot, so the excess lands as cash rather than as a phantom
     * gift — the direction that costs us a cent rather than the one that misstates what a customer holds.
     */
    public Money shareOf(Money owed) {
        if (owed == null) {
            return null;
        }
        if (credit == null || charged == null || charged.signum() <= 0 || credit.signum() <= 0) {
            return Money.zero(owed.currency());
        }
        BigDecimal share = owed.amount().multiply(credit)
                .divide(charged, owed.currency().fractionDigits(), RoundingMode.HALF_UP)
                .min(owed.amount())
                .max(BigDecimal.ZERO);
        return Money.of(share, owed.currency());
    }

    /** Whether any credit was involved at all — the cheap check before building an event nobody needs. */
    public boolean any() {
        return credit != null && credit.signum() > 0;
    }

    /** What the customer paid in credit, as charged. The read surface; {@link #shareOf} is the working end. */
    public Money creditPaid() {
        return credit == null || currency == null ? null : Money.of(credit, currency);
    }

    /**
     * The funding of a booking that was just paid for.
     *
     * <p>{@code credit} in a different currency from {@code charged} is refused rather than ignored: the
     * settlement apportions in the payment currency, so a mismatch means the figure did not come from the
     * settlement and the proportion computed from it would be arbitrary.
     */
    public static CreditFunding of(Money charged, Money credit) {
        if (charged == null || !charged.isPositive()) {
            // Nothing was charged, so there is no proportion — a ratio with a zero denominator is not "0%",
            // it is a question that was never asked. Reads as card-paid, which costs nothing: there is no
            // money to give back either.
            return none();
        }
        if (credit != null && credit.currency() != charged.currency()) {
            throw new IllegalArgumentException("a booking charged in " + charged.currency()
                    + " cannot have been part-paid in " + credit.currency());
        }
        CreditFunding funding = new CreditFunding();
        funding.currency = charged.currency();
        funding.charged = charged.amount();
        funding.credit = credit == null ? BigDecimal.ZERO : credit.amount();
        return funding;
    }

    /** Wholly card-paid — the ordinary case, and what an older booking with no record reads as. */
    public static CreditFunding none() {
        return new CreditFunding();
    }
}
