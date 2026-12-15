package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The response view for {@link RatesForPeriodUseCase} — the NET rate calendar across a date range: one
 * {@link Day} per sellable date, each with its priceable {@link Departure departures}. Money is flattened to a
 * plain {@link BigDecimal} beside the shared {@link #currency}, so amounts serialize as numbers rather than nested
 * {@code Money} objects. {@link CheapestRateView} reuses this view's {@link Departure} shape (the cheapest rate is
 * one calendar departure).
 *
 * <p>Beside the days it carries the excursion's {@link ChildrenPolicyView children policies} (each with its age
 * bands and the adult-price percentage the band pays) and {@link #maxChildAge} — the oldest age still priced as a
 * child (0 when the excursion has no children policy) — so the storefront can render the child-pricing rules from
 * the calendar response without a second call.
 *
 * <p>{@link #lastAvailableDate} is the furthest date the <strong>whole excursion</strong> can still be booked —
 * across all its schedules, not just the requested range — bounded by each schedule's horizon and its own end,
 * whichever is nearer. It is {@code null} (omitted) when the excursion is open-ended (a schedule runs with no
 * horizon and no end).
 *
 * <p>{@link #areaTransfers} lists the excursion's per-area transfer (hotel pickup) offerings — each an area, its
 * pickup window, and its NET surcharge in the shared {@link #currency} (0 = included). It is {@code NON_EMPTY}-
 * omitted when the excursion offers no transfer.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RateCalendarView(Currency currency, LocalDate from, LocalDate to, LocalDate lastAvailableDate,
        int maxChildAge, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ChildrenPolicyView> childrenPolicies,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AreaTransferView> areaTransfers, List<Day> days) {

    public static RateCalendarView of(RateCalendar calendar) {
        return new RateCalendarView(calendar.currency(), calendar.from(), calendar.to(),
                calendar.lastAvailableDate(),
                calendar.maxChildAge(),
                calendar.childrenPolicies().stream().map(RateCalendarView::policyOf).toList(),
                calendar.areaTransfers().stream().map(RateCalendarView::areaTransferOf).toList(),
                calendar.days().stream().map(RateCalendarView::dayOf).toList());
    }

    private static AreaTransferView areaTransferOf(AreaTransfer source) {
        return new AreaTransferView(source.areaId(), amount(source.cost()),
                new AreaTransferView.PickupWindow(
                        source.pickupWindow().earliestMinutes(), source.pickupWindow().latestMinutes()));
    }

    private static ChildrenPolicyView policyOf(ChildrenPolicy source) {
        return new ChildrenPolicyView(source.id(), source.name(), source.usage(),
                source.bands().stream().map(RateCalendarView::bandOf).toList());
    }

    private static ChildrenPolicyView.BandView bandOf(ChildAgeBand source) {
        return new ChildrenPolicyView.BandView(source.label(), source.ageFrom(), source.ageTo(), source.percentage());
    }

    private static Day dayOf(RateCalendar.Day source) {
        return new Day(source.date(), source.departures().stream().map(RateCalendarView::departureOf).toList());
    }

    /** Map one domain departure to the view shape — shared with {@link CheapestRateView}. */
    static Departure departureOf(RateCalendar.Departure source) {
        return new Departure(
                source.date(),
                source.startTime(),
                source.status(),
                source.seats(),
                source.scheduleId(),
                source.priceRuleId(),
                source.offerId(),
                amount(source.perPersonBase()),
                amount(source.perPersonFinal()),
                source.groups().stream().map(RateCalendarView::groupOf).toList());
    }

    private static Group groupOf(RateCalendar.GroupRate source) {
        return new Group(source.paxFrom(), source.paxTo(),
                amount(source.basePrice()), amount(source.pricePerPerson()),
                amount(source.basePriceFinal()), amount(source.pricePerPersonFinal()),
                amount(source.minPaxGroupPrice()), amount(source.minPaxPerPerson()),
                amount(source.minPaxGroupPriceFinal()), amount(source.minPaxPerPersonFinal()));
    }

    /** Flatten a {@link Money} to its plain amount ({@code null}-safe). Shared across the quoting views. */
    static BigDecimal amount(Money money) {
        return money == null ? null : money.amount();
    }

    /** One sellable day and its departures. */
    public record Day(LocalDate date, List<Departure> departures) {
    }

    /**
     * One departure slot with its {@link RateCalendar.DepartureStatus status}. An {@code AVAILABLE} slot carries its
     * seats, resolving ids and the per-person price before/after the best offer; a {@code STOP_SALE} slot (shut by a
     * stop-sale) carries only {@code date} / {@code startTime} / {@code status} — every other field is {@code null}
     * and so {@code NON_NULL}-omitted (and {@code groups} empty), since a shut slot has no price. The {@code groups}
     * brackets exist only for Private excursions; for Shared they are {@code NON_EMPTY}-omitted.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Departure(
            LocalDate date,
            String startTime,
            RateCalendar.DepartureStatus status,
            Integer seats,
            UUID scheduleId,
            UUID priceRuleId,
            UUID offerId,
            BigDecimal perPersonBase,
            BigDecimal perPersonFinal,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Group> groups) {
    }

    /**
     * One group-size bracket (Private), in two views each with an after-offer twin:
     *
     * <ul>
     *   <li>the <strong>cost components</strong> {@code basePrice} (fixed group cost) and {@code pricePerPerson}
     *       (per-head cost) — a client reproduces any party's list total as {@code basePrice + pricePerPerson × pax};</li>
     *   <li>the <strong>min-pax snapshot</strong> {@code minPaxGroupPrice} (whole-group NET at the bracket's floor)
     *       and {@code minPaxPerPerson} (that ÷ {@code paxFrom}) — a concrete headline example at the smallest size.</li>
     * </ul>
     *
     * <p>The {@code *Final} values reflect the best offer resolved against the bracket's floor total (the min-pax
     * finals subtract the saving; the component finals scale by the same factor — exact for a percentage offer,
     * proportional for a fixed one). Each {@code *Final} equals its pre-offer value when no offer applies.
     */
    public record Group(int paxFrom, Integer paxTo,
            BigDecimal basePrice, BigDecimal pricePerPerson,
            BigDecimal basePriceFinal, BigDecimal pricePerPersonFinal,
            BigDecimal minPaxGroupPrice, BigDecimal minPaxPerPerson,
            BigDecimal minPaxGroupPriceFinal, BigDecimal minPaxPerPersonFinal) {
    }

    /**
     * One of the excursion's children policies as shown on the calendar: its id, name, the {@link ChildrenPolicyUsage
     * role} it fills (excursion pricing, transfer pricing, or both), and the ordered {@link BandView age bands}.
     */
    public record ChildrenPolicyView(UUID id, String name, ChildrenPolicyUsage usage, List<BandView> bands) {

        /**
         * One inclusive age band: its label, the {@code [ageFrom, ageTo]} range it covers, and {@code percentage}
         * — the fraction of the adult per-person price a child in the band pays (0 = free, 100 = full).
         */
        public record BandView(String label, int ageFrom, int ageTo, int percentage) {
        }
    }

    /**
     * One of the excursion's per-area transfer (hotel pickup) offerings: the {@code areaId} it serves, its NET
     * {@code cost} surcharge in the calendar's shared currency ({@code 0} = transfer included), and the
     * {@link PickupWindow} minutes before the excursion start that pickup happens.
     */
    public record AreaTransferView(UUID areaId, BigDecimal cost, PickupWindow pickupWindow) {

        /** The pickup window in minutes before the excursion start ({@code earliestMinutes}..{@code latestMinutes}). */
        public record PickupWindow(int earliestMinutes, int latestMinutes) {
        }
    }
}