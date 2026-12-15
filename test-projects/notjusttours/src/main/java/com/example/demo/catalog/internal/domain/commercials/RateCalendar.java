package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The bookable, supplier-NET rate calendar for a date range — the party-less "rate card" the storefront renders.
 * Each sellable departure carries its resolved per-person price (before <em>and</em> after the best applicable
 * offer), the group brackets for a group-priced (Private) excursion, and the ids that resolved it (schedule /
 * price rule / offer). Only days with at least one bookable, priceable departure appear.
 *
 * <p><strong>Amounts are supplier NET.</strong> The platform markup (from the {@code markup} module) is layered on
 * above this. The offer discount is <em>reflected</em> in {@link Departure#perPersonFinal()} and its id carried,
 * so a caller can show the "before / after" pair; group bracket prices are the pre-offer list values.
 *
 * <p>The winning rule per departure is picked with the config's reference party (a single seat for a per-person
 * excursion, a {@code referencePax} group for a group-priced one), so this calendar needs no party of its own.
 *
 * <p>It also carries the excursion's {@link ChildrenPolicy children policies} (their age bands and the adult-price
 * percentage each pays) and {@link #maxChildAge} — the oldest age still priced as a child — so a caller can show
 * the child-pricing rules beside the rate card. Both are excursion-wide, identical for every day in the range.
 *
 * <p>{@link #lastAvailableDate} is the furthest date the whole excursion can still be booked — computed across all
 * its schedules (independent of {@code [from, to]}), bounded per schedule by the nearer of its horizon and its own
 * end — or {@code null} when the excursion is open-ended (a schedule runs with no horizon and no end).
 *
 * <p>{@link #areaTransfers} are the excursion's per-area transfer (hotel pickup) offerings (area + pickup window +
 * NET cost); empty when it offers no transfer. Excursion-wide, identical for every day.
 *
 * @param currency        the currency every amount shares (the excursion's cost currency)
 * @param from            the first date scanned (inclusive)
 * @param to              the last date scanned (inclusive)
 * @param lastAvailableDate the furthest bookable date across all schedules, or {@code null} when open-ended
 * @param maxChildAge     the oldest age still priced as a child (the largest band {@code ageTo} across the
 *                        policies); {@code 0} when the excursion has no children policy
 * @param childrenPolicies the excursion's children policies (one covering both roles, or one per role); empty
 *                        when the excursion prices no children
 * @param areaTransfers   the excursion's per-area transfer offerings (area + pickup window + cost); empty when none
 * @param days            the sellable days, ascending; empty when nothing is sellable in the range
 */
public record RateCalendar(Currency currency, LocalDate from, LocalDate to, LocalDate lastAvailableDate,
        int maxChildAge, List<ChildrenPolicy> childrenPolicies, List<AreaTransfer> areaTransfers, List<Day> days) {

    /** One day and its departures (ascending by start time) — each {@link DepartureStatus#AVAILABLE} or shut. */
    public record Day(LocalDate date, List<Departure> departures) {}

    /** Whether a departure slot can be booked, or is shut by a stop-sale. */
    public enum DepartureStatus { AVAILABLE, STOP_SALE }

    /**
     * One departure slot — self-contained (carries its own {@link #date}) so it can stand alone as the cheapest
     * result. {@link DepartureStatus#AVAILABLE AVAILABLE} slots carry their seats, resolving ids and pricing;
     * {@link DepartureStatus#STOP_SALE STOP_SALE} slots (shut by a stop-sale) carry only {@code date} /
     * {@code startTime} / {@code status} — every priced field is {@code null} (and {@code groups} empty), since a
     * shut slot has no price. Build via {@link #available} / {@link #stopSale}.
     *
     * @param date           the departure date
     * @param startTime      the canonical "HH:mm" slot
     * @param status         whether the slot is bookable or shut by a stop-sale
     * @param seats          seats still sellable now (produced capacity minus seats already sold); {@code null} when stop-saled
     * @param scheduleId     a bookable active schedule producing this departure; {@code null} when stop-saled
     * @param priceRuleId    the winning price rule; {@code null} when stop-saled
     * @param offerId        the best applicable offer, or {@code null} when none applies / stop-saled
     * @param offerKind      the best applicable offer's kind, or {@code null} when none applies / stop-saled
     * @param perPersonBase  the NET list price per person (pre-offer); {@code null} when stop-saled
     * @param perPersonFinal the per-person price after the best offer ({@code == perPersonBase} when none); {@code null} when stop-saled
     * @param groups         the group brackets for a group-priced excursion (pre-offer list prices); empty otherwise / when stop-saled
     */
    public record Departure(
            LocalDate date,
            String startTime,
            DepartureStatus status,
            Integer seats,
            UUID scheduleId,
            UUID priceRuleId,
            UUID offerId,
            OfferKind offerKind,
            Money perPersonBase,
            Money perPersonFinal,
            List<GroupRate> groups) {

        /** A bookable departure with its seats, resolving ids and pricing. */
        public static Departure available(LocalDate date, String startTime, int seats, UUID scheduleId,
                UUID priceRuleId, UUID offerId, OfferKind offerKind, Money perPersonBase, Money perPersonFinal,
                List<GroupRate> groups) {
            return new Departure(date, startTime, DepartureStatus.AVAILABLE, seats, scheduleId, priceRuleId, offerId,
                    offerKind, perPersonBase, perPersonFinal, groups);
        }

        /** A slot shut by a stop-sale — status only, no seats/ids/pricing. */
        public static Departure stopSale(LocalDate date, String startTime) {
            return new Departure(date, startTime, DepartureStatus.STOP_SALE, null, null, null, null, null, null, null,
                    List.of());
        }
    }

    /**
     * One group-size bracket's pricing. It carries two distinct views of the bracket, each with an after-offer twin:
     *
     * <ul>
     *   <li>the <strong>cost components</strong> — {@code basePrice} (the fixed group cost that never changes with
     *       size) and {@code pricePerPerson} (the per-head cost) — so a caller reproduces any party's list total as
     *       {@code basePrice + pricePerPerson × pax};</li>
     *   <li>the <strong>min-pax snapshot</strong> — {@code minPaxGroupPrice} (the whole-group NET at the bracket's
     *       floor, {@code basePrice + pricePerPerson × paxFrom}) and {@code minPaxPerPerson} (that ÷ {@code paxFrom})
     *       — a concrete headline example at the smallest group size.</li>
     * </ul>
     *
     * <p>The {@code *Final} values apply the best offer resolved against the bracket's floor total: the min-pax
     * finals subtract the offer's saving directly, and the component finals scale {@code basePrice} /
     * {@code pricePerPerson} by the same effective factor (exact for a percentage offer; proportional for a
     * fixed-amount one). All {@code *Final} equal their pre-offer value when no offer applies.
     *
     * @param paxFrom                the smallest group size in the bracket
     * @param paxTo                  the largest group size, or {@code null} for an open upper end
     * @param basePrice              the fixed group cost for the bracket (independent of size)
     * @param pricePerPerson         the per-head cost for the bracket
     * @param basePriceFinal         {@code basePrice} after the offer factor
     * @param pricePerPersonFinal    {@code pricePerPerson} after the offer factor
     * @param minPaxGroupPrice       the whole-group NET at {@code paxFrom} ({@code basePrice + pricePerPerson × paxFrom})
     * @param minPaxPerPerson        the implied per-person NET at {@code paxFrom} ({@code minPaxGroupPrice} ÷ paxFrom)
     * @param minPaxGroupPriceFinal  {@code minPaxGroupPrice} after the best offer for that total
     * @param minPaxPerPersonFinal   {@code minPaxGroupPriceFinal} ÷ {@code paxFrom}
     */
    public record GroupRate(int paxFrom, Integer paxTo,
            Money basePrice, Money pricePerPerson,
            Money basePriceFinal, Money pricePerPersonFinal,
            Money minPaxGroupPrice, Money minPaxPerPerson,
            Money minPaxGroupPriceFinal, Money minPaxPerPersonFinal) {}
}
