package com.example.demo.cart;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * The {@link Breakdown} of an excursion cart item, mirroring the storefront calculation
 * ({@code booking/pricing.ts}). Each priced line is {@code cost (supplier NET) → markup → sales}; the offer and the
 * grand total are layered on top:
 *
 * <ul>
 *   <li>{@code pax} — the excursion's priced lines. For a SHARED excursion, one {@link PaxPrice} per traveller (an
 *       adult, or a child at their age). For a PRIVATE excursion, a single {@link PaxType#GROUP} line holding the
 *       whole-party group price (children fold into the head count — no per-child split).</li>
 *   <li>{@code excursion} — the marked-up sum of {@code pax} (the excursion gross, before any offer).</li>
 *   <li>{@code offer} — the excursion's best offer expressed as a marked-up saving ({@code cost} = the NET saving
 *       from the quote, {@code sales} = the same saving grossed at the item's markup); {@code null} when there is no
 *       offer. The transfer is never discounted.</li>
 *   <li>{@code excursionFinal} — {@code excursion.sales() − offer.sales()} (the excursion after the offer).</li>
 *   <li>{@code transfer} — the marked-up whole-party transfer surcharge ({@code cost} = the NET transfer total);
 *       {@code null} when no transfer applies. Carries no offer.</li>
 *   <li>{@code grandTotal} — {@code excursionFinal + transfer.sales()} — what the customer pays for this item.</li>
 * </ul>
 *
 * <p>Amounts are {@link Money} in the cost's own currency (no FX — display-currency conversion is a controller
 * concern). Persisted on the item as polymorphic JSON.
 */
public record ExcursionBreakdown(List<PaxPrice> pax, MarkedUpPrice excursion, MarkedUpPrice offer,
        Money excursionFinal, MarkedUpPrice transfer, Money grandTotal) implements Breakdown {

    public ExcursionBreakdown {
        pax = pax == null ? List.of() : List.copyOf(pax);
    }

    /**
     * Assemble the breakdown from the excursion's priced {@code pax} lines, the (optional) marked-up {@code offer}
     * saving and the (optional) marked-up {@code transfer}. Derives the excursion gross (the sum of the pax lines),
     * subtracts the offer to get {@code excursionFinal}, and adds the transfer to get the {@code grandTotal}.
     */
    public static ExcursionBreakdown of(List<PaxPrice> pax, MarkedUpPrice offer, MarkedUpPrice transfer) {
        MarkedUpPrice excursion = MarkedUpPrice.sum(pax.stream().map(PaxPrice::price).toList());
        Money offerSales = offer == null ? Money.zero(excursion.sales().currency()) : offer.sales();
        Money excursionFinal = excursion.sales().subtract(offerSales);
        Money grandTotal = transfer == null ? excursionFinal : excursionFinal.add(transfer.sales());
        return new ExcursionBreakdown(pax, excursion, offer, excursionFinal, transfer, grandTotal);
    }

    /**
     * Price a breakdown from its supplier NET inputs by applying the platform {@code markupPercentage} to every
     * line: each pax line and the {@code offerSaving} are marked up (so a percentage offer discounts the gross by
     * the same percentage), and the {@code transferTotal} is marked up but carries no offer. {@code offerSaving} /
     * {@code transferTotal} may be {@code null} (no offer / no transfer). This is the domain markup rule; the caller
     * only supplies NET amounts.
     */
    public static ExcursionBreakdown priced(List<PaxNet> paxNets, Money offerSaving, Money transferTotal,
            BigDecimal markupPercentage) {
        List<PaxPrice> pax = paxNets.stream()
                .map(net -> new PaxPrice(net.type(), net.age(), MarkedUpPrice.of(net.net(), markupPercentage)))
                .toList();
        MarkedUpPrice offer = offerSaving == null ? null : MarkedUpPrice.of(offerSaving, markupPercentage);
        MarkedUpPrice transfer = transferTotal == null ? null : MarkedUpPrice.of(transferTotal, markupPercentage);
        return of(pax, offer, transfer);
    }

    @Override
    public Currency currency() {
        return excursion.cost().currency();
    }

    /**
     * The supplier <strong>cost</strong> (NET) side of the grand total, in the item's cost currency —
     * {@code excursion cost − offer cost + transfer cost} (the offer discounts the cost, the transfer adds to
     * it). The counterpart to {@link #grandTotal()} (the sales side); their difference is the platform margin.
     */
    public Money costTotal() {
        Money cost = excursion.cost();
        if (offer != null) {
            cost = cost.subtract(offer.cost());
        }
        if (transfer != null) {
            cost = cost.add(transfer.cost());
        }
        return cost;
    }

    public enum PaxType {
        ADULT,
        CHILD,
        /** The whole-party price of a PRIVATE excursion — a single group line, not per traveller. */
        GROUP
    }

    /**
     * One priced line. {@code type} is the traveller kind (or {@link PaxType#GROUP} for a PRIVATE whole-party line);
     * {@code age} is the child's age for a {@link PaxType#CHILD}, {@code null} otherwise.
     */
    public record PaxPrice(PaxType type, Integer age, MarkedUpPrice price) {
    }

    /**
     * One line's supplier NET price before markup — the input to {@link #priced}. {@code type} is the traveller kind
     * (or {@link PaxType#GROUP} for a PRIVATE whole-party line); {@code age} is the child's age for a
     * {@link PaxType#CHILD}, {@code null} otherwise; {@code net} is the supplier cost the markup is applied to.
     */
    public record PaxNet(PaxType type, Integer age, Money net) {
    }
}
