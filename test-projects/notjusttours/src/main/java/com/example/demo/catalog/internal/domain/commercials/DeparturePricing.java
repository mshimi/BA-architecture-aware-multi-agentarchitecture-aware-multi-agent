package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * The commercials-side pricing resolution for a single departure — the supplier-NET result the aggregate produces
 * over its narrow view of the excursion (id / type / currency). It deliberately carries no excursion policies:
 * child fares, transfer and cancellation are assembled a layer up by a service that also loads the excursion.
 *
 * <p>Exactly one of {@link #adultNet()} / {@link #groupNet()} is set, by pricing shape: a per-person (Shared) rule
 * yields the {@code adultNet} unit (the assembler multiplies by the party and layers child age bands on top); a
 * group-bracket (Private) rule yields the whole-group {@code groupNet} for the party's size. The best applicable
 * offer is <em>resolved</em> ({@link #offerId()} / {@link #offerSaving()}) but never subtracted here.
 *
 * @param scheduleId  a bookable active schedule that produces this departure
 * @param seats       the summed bookable supply at this departure (seats already sold not yet subtracted)
 * @param priceRuleId the winning price rule
 * @param adultNet    per-adult NET for a per-person rule; {@code null} for a group rule
 * @param groupNet    whole-group NET for a group rule; {@code null} for a per-person rule
 * @param offerId     the best applicable offer (discount applied above), or {@code null} when none applies
 * @param offerSaving how much that offer would save off the gross, or {@code null} when no offer applies
 * @param currency    the currency every amount shares
 */
public record DeparturePricing(
        UUID scheduleId,
        int seats,
        UUID priceRuleId,
        Money adultNet,
        Money groupNet,
        UUID offerId,
        Money offerSaving,
        Currency currency) {
}
