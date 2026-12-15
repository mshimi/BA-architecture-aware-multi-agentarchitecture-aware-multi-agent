package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.external.CurrencyGateway;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The <strong>storefront</strong> rate calendar view — the public counterpart to the admin
 * {@code RateCalendarView}. Deliberately its <em>own</em> type (built straight from the domain {@link RateCalendar},
 * not from any admin view) so the public API and the admin portal can evolve independently: a change to what the
 * storefront exposes never touches the admin view, and vice versa. It currently mirrors the same shape, but that is
 * a starting point, not a coupling.
 *
 * <p>One {@link Day} per sellable date, each with its {@link Departure departures} tagged
 * {@link RateCalendar.DepartureStatus AVAILABLE} or {@code STOP_SALE}. Money is flattened to a plain
 * {@link BigDecimal} beside the shared {@link #currency}. It also carries the excursion-wide
 * {@link ChildrenPolicyView children policies} + {@link #maxChildAge}, the {@link AreaTransferView area transfers},
 * and {@link #lastAvailableDate} (the furthest bookable date across all schedules, {@code null} when open-ended).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StorefrontCalendarView(Currency currency, LocalDate from, LocalDate to, LocalDate lastAvailableDate,
        int maxChildAge, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ChildrenPolicyView> childrenPolicies,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AreaTransferView> areaTransfers, List<Day> days) {

    public static StorefrontCalendarView of(RateCalendar calendar) {
        return new StorefrontCalendarView(calendar.currency(), calendar.from(), calendar.to(),
                calendar.lastAvailableDate(),
                calendar.maxChildAge(),
                calendar.childrenPolicies().stream().map(StorefrontCalendarView::policyOf).toList(),
                calendar.areaTransfers().stream().map(StorefrontCalendarView::areaTransferOf).toList(),
                calendar.days().stream().map(StorefrontCalendarView::dayOf).toList());
    }

    /**
     * This calendar with every price converted from {@link #currency} to {@code target} (and {@code currency}
     * relabelled to {@code target}) — the departures' per-person + group prices and the area-transfer costs.
     * Returns {@code this} when there is nothing to convert.
     */
    public StorefrontCalendarView convertTo(Currency target, CurrencyGateway converter) {
        if (target == null || currency == null || target == currency) {
            return this;
        }
        List<AreaTransferView> transfers =
                areaTransfers.stream().map(t -> t.convertTo(currency, target, converter)).toList();
        List<Day> convertedDays = days.stream().map(d -> d.convertTo(currency, target, converter)).toList();
        return new StorefrontCalendarView(target, from, to, lastAvailableDate, maxChildAge, childrenPolicies,
                transfers, convertedDays);
    }

    /**
     * This calendar with the platform markup {@code percentage} applied to every NET price — each departure's
     * per-person and group prices and the area-transfer costs — in {@link #currency}. Call <strong>before</strong>
     * {@link #convertTo}. Returns {@code this} when there is nothing to mark up.
     */
    public StorefrontCalendarView markUp(BigDecimal percentage) {
        if (percentage == null || currency == null) {
            return this;
        }
        List<AreaTransferView> transfers = areaTransfers.stream().map(t -> t.markUp(percentage, currency)).toList();
        List<Day> markedDays = days.stream().map(d -> d.markUp(percentage, currency)).toList();
        return new StorefrontCalendarView(currency, from, to, lastAvailableDate, maxChildAge, childrenPolicies,
                transfers, markedDays);
    }

    private static AreaTransferView areaTransferOf(AreaTransfer source) {
        return new AreaTransferView(source.areaId(), amount(source.cost()),
                new AreaTransferView.PickupWindow(
                        source.pickupWindow().earliestMinutes(), source.pickupWindow().latestMinutes()));
    }

    private static ChildrenPolicyView policyOf(ChildrenPolicy source) {
        return new ChildrenPolicyView(source.id(), source.name(), source.usage(),
                source.bands().stream().map(StorefrontCalendarView::bandOf).toList());
    }

    private static ChildrenPolicyView.BandView bandOf(ChildAgeBand source) {
        return new ChildrenPolicyView.BandView(source.label(), source.ageFrom(), source.ageTo(), source.percentage());
    }

    private static Day dayOf(RateCalendar.Day source) {
        return new Day(source.date(), source.departures().stream().map(StorefrontCalendarView::departureOf).toList());
    }

    private static Departure departureOf(RateCalendar.Departure source) {
        return new Departure(
                source.date(),
                source.startTime(),
                source.status(),
                source.seats(),
                amount(source.perPersonBase()),
                amount(source.perPersonFinal()),
                source.groups().stream().map(StorefrontCalendarView::groupOf).toList());
    }

    private static Group groupOf(RateCalendar.GroupRate source) {
        return new Group(source.paxFrom(), source.paxTo(),
                amount(source.basePrice()), amount(source.pricePerPerson()),
                amount(source.basePriceFinal()), amount(source.pricePerPersonFinal()),
                amount(source.minPaxGroupPrice()), amount(source.minPaxPerPerson()),
                amount(source.minPaxGroupPriceFinal()), amount(source.minPaxPerPersonFinal()));
    }

    /** Flatten a {@link Money} to its plain amount ({@code null}-safe). */
    private static BigDecimal amount(Money money) {
        return money == null ? null : money.amount();
    }

    /** One sellable day and its departures. */
    public record Day(LocalDate date, List<Departure> departures) {

        /** This day with each departure's prices converted from {@code from} to {@code target}. */
        public Day convertTo(Currency from, Currency target, CurrencyGateway converter) {
            return new Day(date, departures.stream().map(dep -> dep.convertTo(from, target, converter)).toList());
        }

        /** This day with each departure's prices marked up by {@code percentage} (in {@code currency}). */
        public Day markUp(BigDecimal percentage, Currency currency) {
            return new Day(date, departures.stream().map(dep -> dep.markUp(percentage, currency)).toList());
        }
    }

    /**
     * One departure slot with its {@link RateCalendar.DepartureStatus status}. An {@code AVAILABLE} slot carries its
     * seats and the per-person price before/after the best offer; a {@code STOP_SALE} slot carries only
     * {@code date} / {@code startTime} / {@code status} — every other field is {@code null} (and so
     * {@code NON_NULL}-omitted, {@code groups} empty), since a shut slot has no price. Unlike the admin calendar it
     * carries <strong>no resolving ids</strong> (schedule / price rule / offer) — internal pricing configuration
     * stays off the public API.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Departure(
            LocalDate date,
            String startTime,
            RateCalendar.DepartureStatus status,
            Integer seats,
            BigDecimal perPersonBase,
            BigDecimal perPersonFinal,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Group> groups) {

        /**
         * This departure with its per-person prices and group brackets converted from {@code from} to {@code target}
         * (a stop-saled slot has no prices, so nothing changes).
         */
        public Departure convertTo(Currency from, Currency target, CurrencyGateway converter) {
            return new Departure(date, startTime, status, seats,
                    converter.convert(perPersonBase, from, target),
                    converter.convert(perPersonFinal, from, target),
                    groups.stream().map(g -> g.convertTo(from, target, converter)).toList());
        }

        /** This departure with its per-person prices and group brackets marked up by {@code percentage}. */
        public Departure markUp(BigDecimal percentage, Currency currency) {
            return new Departure(date, startTime, status, seats,
                    StorefrontMarkup.apply(perPersonBase, percentage, currency),
                    StorefrontMarkup.apply(perPersonFinal, percentage, currency),
                    groups.stream().map(g -> g.markUp(percentage, currency)).toList());
        }
    }

    /**
     * One group-size bracket (Private): the {@code basePrice} / {@code pricePerPerson} cost components (reproduce any
     * party's list total as {@code basePrice + pricePerPerson × pax}) and the {@code minPax*} snapshot at the
     * bracket's floor, each with an after-offer {@code *Final} twin.
     */
    public record Group(int paxFrom, Integer paxTo,
            BigDecimal basePrice, BigDecimal pricePerPerson,
            BigDecimal basePriceFinal, BigDecimal pricePerPersonFinal,
            BigDecimal minPaxGroupPrice, BigDecimal minPaxPerPerson,
            BigDecimal minPaxGroupPriceFinal, BigDecimal minPaxPerPersonFinal) {

        /** This bracket with all of its cost components and min-pax figures converted from {@code from} to {@code target}. */
        public Group convertTo(Currency from, Currency target, CurrencyGateway converter) {
            return new Group(paxFrom, paxTo,
                    converter.convert(basePrice, from, target),
                    converter.convert(pricePerPerson, from, target),
                    converter.convert(basePriceFinal, from, target),
                    converter.convert(pricePerPersonFinal, from, target),
                    converter.convert(minPaxGroupPrice, from, target),
                    converter.convert(minPaxPerPerson, from, target),
                    converter.convert(minPaxGroupPriceFinal, from, target),
                    converter.convert(minPaxPerPersonFinal, from, target));
        }

        /** This bracket with all of its cost components and min-pax figures marked up by {@code percentage}. */
        public Group markUp(BigDecimal percentage, Currency currency) {
            return new Group(paxFrom, paxTo,
                    StorefrontMarkup.apply(basePrice, percentage, currency),
                    StorefrontMarkup.apply(pricePerPerson, percentage, currency),
                    StorefrontMarkup.apply(basePriceFinal, percentage, currency),
                    StorefrontMarkup.apply(pricePerPersonFinal, percentage, currency),
                    StorefrontMarkup.apply(minPaxGroupPrice, percentage, currency),
                    StorefrontMarkup.apply(minPaxPerPerson, percentage, currency),
                    StorefrontMarkup.apply(minPaxGroupPriceFinal, percentage, currency),
                    StorefrontMarkup.apply(minPaxPerPersonFinal, percentage, currency));
        }
    }

    /** One of the excursion's children policies: its id, name, {@link ChildrenPolicyUsage role} and age bands. */
    public record ChildrenPolicyView(UUID id, String name, ChildrenPolicyUsage usage, List<BandView> bands) {

        /** One inclusive age band and the percentage of the adult per-person price a child in it pays. */
        public record BandView(String label, int ageFrom, int ageTo, int percentage) {
        }
    }

    /**
     * One per-area transfer (hotel pickup) offering: the {@code areaId}, its NET {@code cost} surcharge in the
     * calendar's shared currency ({@code 0} = included), and the {@link PickupWindow} minutes before the start.
     */
    public record AreaTransferView(UUID areaId, BigDecimal cost, PickupWindow pickupWindow) {

        /** This transfer with its {@code cost} converted from {@code from} to {@code target}. */
        public AreaTransferView convertTo(Currency from, Currency target, CurrencyGateway converter) {
            return new AreaTransferView(areaId, converter.convert(cost, from, target), pickupWindow);
        }

        /** This transfer with its {@code cost} marked up by {@code percentage} (in {@code currency}). */
        public AreaTransferView markUp(BigDecimal percentage, Currency currency) {
            return new AreaTransferView(areaId, StorefrontMarkup.apply(cost, percentage, currency), pickupWindow);
        }

        /** The pickup window in minutes before the excursion start. */
        public record PickupWindow(int earliestMinutes, int latestMinutes) {
        }
    }
}
