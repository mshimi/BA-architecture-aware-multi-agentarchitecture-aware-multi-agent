package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfig;
import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracketInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.PeriodInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Shared builders for the pure in-memory {@link ExcursionCommercials} quoting tests — a {@link CommercialExcursion}
 * double plus schedule / price-rule / stop-sale / offer / config factories, all keyed by one {@link #EXCURSION_ID}
 * in EUR. Keeps the {@code Quoting} tests declarative and free of construction noise.
 */
final class CommercialsQuotingFixtures {

    static final UUID EXCURSION_ID = UUID.randomUUID();
    static final UUID SUPPLIER_ID = UUID.randomUUID();

    private CommercialsQuotingFixtures() {
    }

    // ── Excursion (narrow read) ─────────────────────────────────────────────────────────────────────────

    static CommercialExcursion excursion(ExcursionType type) {
        return excursion(type, true);
    }

    static CommercialExcursion excursion(ExcursionType type, boolean published) {
        return excursion(type, published, PaxRange.defaultRange(), ChildAdmission.defaultAdmission());
    }

    /** An excursion double with explicit party-size and child-admission gates (the admission tests). */
    static CommercialExcursion excursion(ExcursionType type, PaxRange paxRange, ChildAdmission admission) {
        return excursion(type, true, paxRange, admission);
    }

    static CommercialExcursion excursion(ExcursionType type, boolean published, PaxRange paxRange,
            ChildAdmission admission) {
        return new CommercialExcursion() {
            @Override
            public UUID id() {
                return EXCURSION_ID;
            }

            @Override
            public UUID supplierId() {
                return SUPPLIER_ID;
            }

            @Override
            public String slug() {
                return "fixture-excursion";
            }

            @Override
            public ExcursionType type() {
                return type;
            }

            @Override
            public Currency currency() {
                return Currency.EUR;
            }

            @Override
            public boolean isPublished() {
                return published;
            }

            @Override
            public PaxRange paxRange() {
                return paxRange;
            }

            @Override
            public ChildAdmission childAdmission() {
                return admission;
            }

            // The pure-in-memory quoting fixtures model no transfer / children / cancellation policy — the full
            // BookingQuote assembly is covered end-to-end (with a real Excursion) by the use-case integration test.
            @Override
            public TransferRequirement transferRequirement() {
                return TransferRequirement.UNAVAILABLE;
            }

            @Override
            public com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode
                    confirmationMode() {
                return com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode.INSTANT;
            }

            @Override
            public Optional<AreaTransfer> areaTransfer(UUID areaId) {
                return Optional.empty();
            }

            @Override
            public List<AreaTransfer> areaTransfers() {
                return List.of();
            }

            @Override
            public Optional<ChildrenPolicy> excursionChildrenPolicy() {
                return Optional.empty();
            }

            @Override
            public Optional<ChildrenPolicy> transferChildrenPolicy() {
                return Optional.empty();
            }

            @Override
            public Optional<CancellationPolicy> cancellationPolicy() {
                return Optional.empty();
            }
        };
    }

    // ── Schedules (default booking window: 7-day lead, no horizon, unbounded season) ─────────────────────

    static Schedule dailySchedule(int seats, String... startTimes) {
        return schedule(PatternKind.DAILY, Set.of(), List.of(), seats, startTimes);
    }

    /** A daily schedule whose {@code seats} are one POOLED day allotment shared across its start times. */
    static Schedule pooledDailySchedule(int seats, String... startTimes) {
        return Schedule.create(EXCURSION_ID, new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), null, null, List.of(startTimes),
                CapacityKind.POOLED, seats, null, null));
    }

    static Schedule weeklySchedule(int seats, Set<DayOfWeek> weekdays, String... startTimes) {
        return schedule(PatternKind.WEEKLY, weekdays, List.of(), seats, startTimes);
    }

    static Schedule explicitDatesSchedule(int seats, List<LocalDate> dates, String... startTimes) {
        return schedule(PatternKind.EXPLICIT_DATES, Set.of(), dates, seats, startTimes);
    }

    private static Schedule schedule(PatternKind pattern, Set<DayOfWeek> weekdays, List<LocalDate> dates, int seats,
            String... startTimes) {
        return Schedule.create(EXCURSION_ID, new ScheduleInput(
                pattern, weekdays, 1, dates, null, null, List.of(startTimes), CapacityKind.PER_DEPARTURE, seats, null, null));
    }

    // ── Price rules ─────────────────────────────────────────────────────────────────────────────────────

    static PriceRule perPersonRule(String amount, LocalDate from) {
        return perPersonRule(amount, from, List.of(), 0);
    }

    static PriceRule perPersonRule(String amount, LocalDate from, List<String> startTimes, int priority) {
        return PriceRule.create(EXCURSION_ID, ExcursionType.SHARED, Currency.EUR,
                new PriceRuleInput(amount, List.of(), from, null, null, null, startTimes, priority));
    }

    static PriceRule groupRule(LocalDate from, GroupBracketInput... brackets) {
        return PriceRule.create(EXCURSION_ID, ExcursionType.PRIVATE, Currency.EUR,
                new PriceRuleInput(null, List.of(brackets), from, null, null, null, List.of(), 0));
    }

    /** A flat-only bracket (no per-head rate): {@code total = basePrice}. */
    static GroupBracketInput bracket(int paxFrom, Integer paxTo, String basePrice) {
        return new GroupBracketInput(paxFrom, paxTo, basePrice, "0.00");
    }

    /** A two-part bracket: {@code total = basePrice + pricePerPerson × pax}. */
    static GroupBracketInput bracket(int paxFrom, Integer paxTo, String basePrice, String pricePerPerson) {
        return new GroupBracketInput(paxFrom, paxTo, basePrice, pricePerPerson);
    }

    // ── Stop-sales ──────────────────────────────────────────────────────────────────────────────────────

    static StopSale stopSale(LocalDate from, LocalDate to, String... slots) {
        return StopSale.create(EXCURSION_ID,
                new StopSaleInput(List.of(new PeriodInput(from, to, List.of(slots))), "closure"));
    }

    // ── Offers (fully-closed windows covering {@code around}'s departures and today's booking date) ─────

    /** A percentage offer over a wide window that covers {@code around}'s departures and today's booking date. */
    static Offer percentageOffer(int percent, LocalDate around) {
        return offer(OfferKind.PERCENTAGE_DISCOUNT, percent, null, around);
    }

    /** A fixed-price offer: each fare unit (per-person / whole-group flat) becomes {@code amount}. */
    static Offer fixedPriceOffer(String amount, LocalDate around) {
        return offer(OfferKind.FIXED_PRICE, 0, amount, around);
    }

    /** A minus-amount offer: {@code amount} off each fare unit, clamped at zero. */
    static Offer minusPriceOffer(String amount, LocalDate around) {
        return offer(OfferKind.MINUS_PRICE, 0, amount, around);
    }

    private static Offer offer(OfferKind kind, int percent, String amount, LocalDate around) {
        return Offer.create(EXCURSION_ID, new OfferInput(
                kind, percent, amount, 0,
                around.minusDays(30), around.plusDays(120),          // departure window
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(120), // booking window (covers today)
                List.of(), 0), Currency.EUR);
    }

    // ── Config / aggregate ──────────────────────────────────────────────────────────────────────────────

    static CommercialConfig config(ConflictStrategy conflict, OfferStrategy offer, int referencePax,
            int rateWindowDays) {
        return CommercialConfig.of(EXCURSION_ID, conflict, offer, referencePax, rateWindowDays);
    }

    static CommercialConfig defaults() {
        return CommercialConfig.defaults(EXCURSION_ID);
    }

    static ExcursionCommercials commercials(CommercialExcursion excursion, List<PriceRule> rules,
            List<Schedule> schedules, List<StopSale> stopSales, List<Offer> offers, CommercialConfig config) {
        return new ExcursionCommercials(excursion, rules, schedules, stopSales, offers, config);
    }

    static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }
}
