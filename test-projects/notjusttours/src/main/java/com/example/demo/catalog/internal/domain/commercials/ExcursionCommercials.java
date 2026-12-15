package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfig;
import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracket;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PrivatePriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.SharedPriceRule;
import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.time.BusinessTime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The NON-PERSISTENT aggregate that gathers all of one excursion's commercial state — its price rules,
 * schedules, stop-sales, offers and resolution config — behind a single boundary for admin management and
 * quoting.
 *
 * <p>It is never stored as a unit: an application service assembles it on demand from the excursion (via the
 * narrow {@link CommercialExcursion} read) plus the standalone entities loaded from their own repositories; the
 * individual entities are what get persisted. The commercials side only READS the excursion; it can never mutate
 * it.
 *
 * <p>It implements both roles it is segregated into: {@link Quoting} — what a departure or a booking costs, the
 * path the storefront and {@code BookingPricing} take — and {@link CommercialsManagement}, the ten edit commands
 * the admin platform drives. Quoting is read-only by construction, so pricing a booking can never mutate a rule.
 */
public final class ExcursionCommercials implements Quoting, CommercialsManagement {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final CommercialExcursion excursion;

    /**
     * The zone this excursion's wall-clock times mean — resolved at assembly from the excursion's override and
     * its city's zone, because the city lives in another module and the aggregate must not reach for it.
     *
     * <p>Part of the assembled aggregate rather than looked up per call, so a quote and the calendar behind it
     * cannot disagree. It is therefore also cached with the aggregate: a city that changes zone needs the
     * commercials cache dropped for its excursions, the same way a price change does.
     */
    private final ZoneId zone;
    private final Pricing pricing;
    private final Schedules schedules;
    private final StopSales stopSales;
    private final Offers offers;
    private final SoldSeats soldSeats;
    private CommercialConfig config;

    /**
     * Convenience overload defaulting the sold-seat ledger and the zone.
     *
     * <p><strong>Tests only.</strong> The one production assembly site passes both explicitly
     * ({@code ExcursionCommercialsRepositoryAdapter.assemble}); reaching for this in production code would price
     * a product on the business's clock rather than its own, silently.
     */
    public ExcursionCommercials(CommercialExcursion excursion, List<PriceRule> rules, List<Schedule> schedules,
            List<StopSale> stopSales, List<Offer> offers, CommercialConfig config) {
        this(excursion, rules, schedules, stopSales, offers, config, SoldSeats.NONE);
    }

    /** Convenience overload defaulting the zone to the business's own — see the six-arg overload: tests only. */
    public ExcursionCommercials(CommercialExcursion excursion, List<PriceRule> rules, List<Schedule> schedules,
            List<StopSale> stopSales, List<Offer> offers, CommercialConfig config, SoldSeats soldSeats) {
        this(excursion, rules, schedules, stopSales, offers, config, soldSeats,
                BusinessTime.ZONE);
    }

    public ExcursionCommercials(CommercialExcursion excursion, List<PriceRule> rules, List<Schedule> schedules,
            List<StopSale> stopSales, List<Offer> offers, CommercialConfig config, SoldSeats soldSeats,
            ZoneId zone) {
        this.zone = zone == null ? BusinessTime.ZONE : zone;
        this.excursion = excursion;
        this.pricing = new Pricing(rules);
        this.schedules = new Schedules(schedules);
        this.stopSales = new StopSales(stopSales);
        this.offers = new Offers(offers);
        this.soldSeats = soldSeats == null ? SoldSeats.NONE : soldSeats;
        this.config = config;
    }

    // ── Accessors (read side — used to persist the assembled parts) ─────────────────────────────────────

    /** The zone this excursion's wall-clock times mean — what a booking freezes at purchase. */
    public ZoneId zone() {
        return zone;
    }

    /** The id of the excursion these commercials belong to — the aggregate's identity. */
    public UUID excursionId() {
        return excursion.id();
    }

    /** The owning supplier's id — what a supplier-scoped command is checked against (CC-1). */
    public UUID supplierId() {
        return excursion.supplierId();
    }

    /** Whether the excursion is currently published (publicly live). */
    public boolean isPublished() {
        return excursion.isPublished();
    }

    /** The excursion's storefront slug — the public URL key for its live card. */
    public String slug() {
        return excursion.slug();
    }

    /** The excursion's pricing/structure type. */
    public ExcursionType type() {
        return excursion.type();
    }

    /** Whether transfer is required / optional / unavailable for this excursion. */
    public TransferRequirement transferRequirement() {
        return excursion.transferRequirement();
    }

    /** ON-REQUEST feature: how bookings of this excursion are confirmed (instant vs supplier-confirmed). */
    public com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode confirmationMode() {
        return excursion.confirmationMode();
    }

    /** Supply and storefront commitments, before any channel allocation. One fresh ledger read per range. */
    public java.util.List<com.example.demo.catalog.ChannelSeatQueries.Day> channelSeats(LocalDate from,LocalDate to) {
        var held=soldSeats.window(from,to);
        var days=new ArrayList<com.example.demo.catalog.ChannelSeatQueries.Day>();
        for(var date=from;!date.isAfter(to);date=date.plusDays(1)) {
            var slots=new ArrayList<com.example.demo.catalog.ChannelSeatQueries.Slot>();
            for(var time:schedules.slotsOn(date)) {
                var supply=schedules.producedSeats(date,time);
                slots.add(new com.example.demo.catalog.ChannelSeatQueries.Slot(time,supply.perDeparture(),supply.pooled(),
                        held.held(date,time.format(HHMM)),stopSales.covers(date,time)));
            }
            days.add(new com.example.demo.catalog.ChannelSeatQueries.Day(date,List.copyOf(slots),held.heldOn(date)));
        }
        return List.copyOf(days);
    }

    public List<PriceRule> priceRules() {
        return pricing.all();
    }

    public List<Schedule> schedules() {
        return schedules.all();
    }

    public List<StopSale> stopSales() {
        return stopSales.all();
    }

    public List<Offer> offers() {
        return offers.all();
    }

    public CommercialConfig config() {
        return config;
    }

    // ── Management (admin / supplier platform edit commands) ────────────────────────────────────────────

    @Override
    public void adjustConfig(ConflictStrategy conflict, OfferStrategy offer, Integer referencePax,
            Integer rateWindowDays) {
        config.update(conflict, offer, referencePax, rateWindowDays);
    }

    @Override
    public void resetConfig() {
        config.deactivate();
    }

    @Override
    public UUID openSchedule(ScheduleInput input) {
        Schedule schedule = Schedule.create(excursionId(), input);
        schedules.add(schedule);
        return schedule.id();
    }

    @Override
    public void closeSchedule(UUID scheduleId) {
        schedules.find(scheduleId)
                .orElseThrow(() -> new CommercialsException.ScheduleNotFound(scheduleId))
                .deactivate();
    }

    @Override
    public UUID addStopSale(StopSaleInput input) {
        StopSale stopSale = StopSale.create(excursionId(), input);
        stopSales.add(stopSale);
        return stopSale.id();
    }

    @Override
    public void removeStopSale(UUID stopSaleId) {
        stopSales.find(stopSaleId)
                .orElseThrow(() -> new CommercialsException.StopSaleNotFound(stopSaleId))
                .deactivate();
    }

    @Override
    public UUID introducePriceRule(PriceRuleInput input) {
        PriceRule rule = PriceRule.create(excursion.id(), excursion.type(), excursion.currency(), input);
        pricing.add(rule);
        return rule.id();
    }

    @Override
    public void retirePriceRule(UUID ruleId) {
        pricing.find(ruleId)
                .orElseThrow(() -> new CommercialsException.PriceRuleNotFound(ruleId))
                .deactivate();
    }

    /**
     * The type-change cascade (D2): deactivate <em>every</em> active price rule. After SHARED ↔ PRIVATE the
     * pricing shape is different by definition, so no existing rule can be right — the excursion is re-priced
     * from scratch. Rules are kept (they are the price history); returns how many actually flipped, so a
     * redelivered event is a harmless zero.
     */
    public int deactivateAllPriceRules() {
        return pricing.deactivateAll();
    }

    /**
     * Withdraw every live offer in one pass — the currency-change cascade. Offers are kept as history, exactly
     * like a single withdraw; idempotent, returns how many actually flipped so a redelivered event is a
     * harmless zero.
     */
    public int withdrawAllOffers() {
        return offers.withdrawAll();
    }

    // ── Replace ("edit" without editing): rows stay immutable — retire the old, create the new, one tx ────

    /** Replace an ACTIVE price rule with a corrected one; the old row survives retired, history intact. */
    public UUID replacePriceRule(UUID ruleId, PriceRuleInput input) {
        PriceRule old = pricing.find(ruleId)
                .orElseThrow(() -> new CommercialsException.PriceRuleNotFound(ruleId));
        if (!old.deactivate()) {
            throw new CommercialsException.ReplaceTargetRetired("price rule", ruleId);
        }
        return introducePriceRule(input);
    }

    /** Replace an ACTIVE schedule with a corrected one. */
    public UUID replaceSchedule(UUID scheduleId, ScheduleInput input) {
        Schedule old = schedules.find(scheduleId)
                .orElseThrow(() -> new CommercialsException.ScheduleNotFound(scheduleId));
        if (!old.deactivate()) {
            throw new CommercialsException.ReplaceTargetRetired("schedule", scheduleId);
        }
        return openSchedule(input);
    }

    /** Replace an ACTIVE stop-sale with a corrected one. */
    public UUID replaceStopSale(UUID stopSaleId, StopSaleInput input) {
        StopSale old = stopSales.find(stopSaleId)
                .orElseThrow(() -> new CommercialsException.StopSaleNotFound(stopSaleId));
        if (!old.deactivate()) {
            throw new CommercialsException.ReplaceTargetRetired("stop-sale", stopSaleId);
        }
        return addStopSale(input);
    }

    /** Replace a live offer with a corrected one. */
    public UUID replaceOffer(UUID offerId, OfferInput input) {
        Offer old = offers.find(offerId)
                .orElseThrow(() -> new CommercialsException.OfferNotFound(offerId));
        if (!old.withdraw()) {
            throw new CommercialsException.ReplaceTargetRetired("offer", offerId);
        }
        return launchOffer(input);
    }

    @Override
    public UUID launchOffer(OfferInput input) {
        Offer offer = Offer.create(excursion.id(), input, excursion.currency());
        offers.add(offer);
        return offer.id();
    }

    @Override
    public void withdrawOffer(UUID offerId) {
        offers.find(offerId)
                .orElseThrow(() -> new CommercialsException.OfferNotFound(offerId))
                .withdraw();
    }

    // ── Quoting (storefront, supplier NET — markup + offers layered on above) ────────────────────────────

    @Override
    public RateCalendar ratesForPeriod(LocalDate from, LocalDate to, boolean applyOffer, boolean applyRelease,
            LocalDate bookingDate, Instant now) {
        // Note: the publication / "ignorePublished" gate is applied upstream by the quoting use case — this
        // aggregate only sees the narrow commercials view (no excursion status), so it quotes whenever there is
        // sellable supply. Everything below is supplier NET.
        List<RateCalendar.Day> days = new ArrayList<>();

        // 1. Guard the range: a null or inverted [from, to] yields an empty calendar.
        if (from != null && to != null && !from.isAfter(to)) {

            // 2. Resolve the quote context once: the reference booking date the windows are checked against
            //    ("now" for the release gating arrives beside it — the aggregate reads no clock of its own),
            //    and the reference party (1 seat for per-person, a referencePax group for group-priced) that
            //    selects the winning rule.
            LocalDate quoteDate = java.util.Objects.requireNonNull(bookingDate,
                    "quoting needs its reference date — the caller's clock says what day it is");
            Party reference = referenceParty();
            int referencePax = referencePax();

            // 3. Walk each day in the range and resolve its sellable departures (availability + price + offer).
            //    Sold seats are fetched once for the whole range (one ledger query, live), looked up per slot.
            SoldSeats.Window sold = soldSeats.window(from, to);
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                List<RateCalendar.Departure> departures =
                        departuresOn(date, quoteDate, now, reference, referencePax, applyOffer, applyRelease, sold);

                // 4. Keep only days that have at least one sellable departure.
                if (!departures.isEmpty()) {
                    days.add(new RateCalendar.Day(date, departures));
                }
            }
        }

        // 5. Assemble the calendar in the excursion's currency, with the excursion-wide children policies, the
        //    oldest age still priced as a child, and the furthest bookable date across all schedules (anchored at
        //    the quote's own reference date, independent of the requested range) alongside the days.
        LocalDate lastAvailableDate = schedules.lastAvailableDate(bookingDate).orElse(null);
        return new RateCalendar(excursion.currency(), from, to, lastAvailableDate,
                excursion.maxChildAge(), excursion.childrenPolicies(), excursion.areaTransfers(), days);
    }

    /**
     * The departures on one date — one per produced, priceable slot, each tagged {@link RateCalendar.DepartureStatus
     * AVAILABLE} or {@code STOP_SALE}. A stop-saled slot is surfaced as {@code STOP_SALE} with no pricing (still a
     * real, produced slot — just shut); an {@code AVAILABLE} slot additionally passes the booking-window (release)
     * gating when {@code applyRelease} is set, and folds the best offer into the per-person final when
     * {@code applyOffer} is. Slots no schedule produces or no rule can price are not departures and are omitted.
     * Seats already sold (the {@code sold} window) are subtracted from the supply; a fully-sold slot is omitted
     * like an unreleased one.
     */
    /**
     * What may still be sold for one departure: per-departure supply minus the SLOT's holds, plus pooled
     * supply minus the whole DAY's holds — each side clamped at zero before summing. When both kinds produce
     * one slot (a discouraged configuration), the slot's holds are subtracted on the per-departure side AND
     * ride inside the day sum against the pool — deliberately conservative: holds carry no schedule
     * attribution, so seats can be under-advertised on a mixed slot but never oversold.
     */
    private static int remainingSeats(Schedules.SeatSupply supply, SoldSeats.Window sold, LocalDate date,
            String startTime) {
        return Math.max(0, supply.perDeparture() - sold.held(date, startTime))
                + Math.max(0, supply.pooled() - sold.heldOn(date));
    }

    /**
     * The seats still sellable for one departure at {@code now}, with the live ledger taken off — {@code 0}
     * whenever the slot cannot currently be sold at all (not produced, stop-saled, or outside its booking
     * window). The payment-initiation hard re-check (docs/features/seat-reservation.md): deliberately a bare
     * count with no pricing and no exceptions, because the caller only asks "does this party still fit".
     */
    public int remainingSeats(LocalDate departureDate, String startTime, Instant now) {
        LocalTime slot;
        try {
            slot = LocalTime.parse(startTime);
        } catch (java.time.format.DateTimeParseException unparseable) {
            return 0;
        }
        if (stopSales.covers(departureDate, slot)) {
            return 0;
        }
        Schedules.SeatSupply supply = schedules.bookableSeats(departureDate, slot, now, zone);
        if (supply.total() <= 0 || schedules.bookableScheduleId(departureDate, slot, now, zone).isEmpty()) {
            return 0;
        }
        return remainingSeats(supply, soldSeats.window(departureDate, departureDate), departureDate,
                slot.format(HHMM));
    }

    private List<RateCalendar.Departure> departuresOn(LocalDate date, LocalDate bookingDate, Instant now,
            Party reference, int referencePax, boolean applyOffer, boolean applyRelease, SoldSeats.Window sold) {
        List<RateCalendar.Departure> departures = new ArrayList<>();
        for (LocalTime slot : schedules.slotsOn(date)) {
            String startTime = slot.format(HHMM);

            // Only a slot that a schedule produces AND a rule can price is a real departure; others are never listed.
            // The config's conflict strategy decides which rule wins when several match.
            Optional<UUID> producingSchedule = schedules.producingScheduleId(date, slot);
            Optional<PriceRule> resolved =
                    pricing.resolveRule(date, bookingDate, startTime, reference, excursion.type(), config.conflict());
            if (producingSchedule.isEmpty() || resolved.isEmpty()) {
                continue;
            }

            // A stop-sale shuts the slot outright: surface it as STOP_SALE with no pricing (independent of release).
            if (stopSales.covers(date, slot)) {
                departures.add(RateCalendar.Departure.stopSale(date, startTime));
                continue;
            }

            // Available: apply the booking-window (release) gating for the bookable seat count and schedule,
            // then take off what is already sold — what remains is what the storefront may still sell.
            Schedules.SeatSupply supply = applyRelease
                    ? schedules.bookableSeats(date, slot, now, zone)
                    : schedules.producedSeats(date, slot);
            Optional<UUID> scheduleId = applyRelease
                    ? schedules.bookableScheduleId(date, slot, now, zone)
                    : producingSchedule;
            if (supply.total() <= 0 || scheduleId.isEmpty()) {
                continue; // produced but not yet bookable in this window
            }
            int seats = remainingSeats(supply, sold, date, startTime);
            if (seats <= 0) {
                continue; // every produced seat is already sold
            }

            PriceRule rule = resolved.get();
            Money base = rule.baseCost(reference).orElseThrow(); // resolveRule only returns a rule that can price it

            // The best offer (when applied) is taken off the reference-party total; per-person is a division.
            UUID offerId = null;
            OfferKind offerKind = null;
            Money finalTotal = base;
            if (applyOffer) {
                Optional<AppliedOffer> offer = offers.bestOffer(base, date, bookingDate, startTime, config.offer());
                if (offer.isPresent()) {
                    offerId = offer.get().offerId();
                    offerKind = OfferKind.valueOf(offer.get().kind());
                    finalTotal = base.subtract(offer.get().saving());
                }
            }

            departures.add(RateCalendar.Departure.available(date, startTime, seats, scheduleId.get(), rule.id(),
                    offerId, offerKind, perPerson(base, referencePax), perPerson(finalTotal, referencePax),
                    groupRates(rule, date, bookingDate, startTime, applyOffer)));
        }
        return departures;
    }

    @Override
    public Optional<RateCalendar.Departure> cheapestRate(LocalDate from, LocalDate bookingDate, Instant now) {
        LocalDate end = from.plusDays(config.rateWindowDays() - 1L); // window is inclusive of `from`
        return ratesForPeriod(from, end, bookingDate, now).days().stream()
                .flatMap(day -> day.departures().stream())
                .filter(departure -> departure.status() == RateCalendar.DepartureStatus.AVAILABLE) // shut slots have no price
                .min(Comparator.comparing(RateCalendar.Departure::perPersonFinal));
    }

    // ── Quoting helpers ──────────────────────────────────────────────────────────────────────────────────

    /**
     * The party the rate card is quoted for: a group of the config's {@code referencePax} for a group-priced
     * (Private) excursion, or a single seat for a per-person (Shared) one.
     */
    private Party referenceParty() {
        // A group of referencePax participants for group-priced excursions (its head count is the group size),
        // or a single seat for per-person.
        return excursion.type().usesGroupBrackets()
                ? new Party(config.referencePax(), List.of())
                : new Party(1, List.of());
    }

    /** The reference party's head count — {@code referencePax} for a group-priced excursion, 1 for per-person. */
    private int referencePax() {
        return excursion.type().usesGroupBrackets() ? config.referencePax() : 1;
    }

    /**
     * A group-priced rule's brackets as list rates (each with its implied per-person, before and after the offer);
     * empty for a per-person rule. The offer is re-resolved against each bracket's own floor total, so a bracket's
     * {@code *Final} matches what a booking at that bracket's floor would be quoted (a threshold offer can therefore
     * discount one bracket and not another). With {@code applyOffer} off the {@code *Final} pair equals the pre-offer
     * pair.
     */
    private List<RateCalendar.GroupRate> groupRates(PriceRule rule, LocalDate date, LocalDate bookingDate,
            String startTime, boolean applyOffer) {
        if (!(rule instanceof PrivatePriceRule privateRule)) {
            return List.of();
        }
        Currency currency = excursion.currency();
        List<RateCalendar.GroupRate> rates = new ArrayList<>();
        for (GroupBracket bracket : privateRule.brackets()) {
            Money basePrice = bracket.basePrice();
            Money pricePerPerson = bracket.pricePerPerson() == null ? Money.zero(currency) : bracket.pricePerPerson();
            Money minPaxGroupPrice = bracket.priceFor(bracket.paxFrom()); // the whole-group NET at the bracket's floor

            // Resolve the best offer against the floor total; the components take the same effective factor (exact for
            // a percentage offer, proportional for a fixed-amount one).
            Money minPaxGroupPriceFinal = minPaxGroupPrice;
            Money basePriceFinal = basePrice;
            Money pricePerPersonFinal = pricePerPerson;
            if (applyOffer) {
                Optional<AppliedOffer> offer =
                        offers.bestOffer(minPaxGroupPrice, date, bookingDate, startTime, config.offer());
                if (offer.isPresent()) {
                    minPaxGroupPriceFinal = minPaxGroupPrice.subtract(offer.get().saving());
                    basePriceFinal = scaleToFactor(basePrice, minPaxGroupPriceFinal, minPaxGroupPrice);
                    pricePerPersonFinal = scaleToFactor(pricePerPerson, minPaxGroupPriceFinal, minPaxGroupPrice);
                }
            }

            rates.add(new RateCalendar.GroupRate(bracket.paxFrom(), bracket.paxTo(),
                    basePrice, pricePerPerson, basePriceFinal, pricePerPersonFinal,
                    minPaxGroupPrice, perPerson(minPaxGroupPrice, bracket.paxFrom()),
                    minPaxGroupPriceFinal, perPerson(minPaxGroupPriceFinal, bracket.paxFrom())));
        }
        return rates;
    }

    /**
     * {@code component × (finalTotal ÷ baseTotal)} at the currency's scale — applies the bracket's effective offer
     * factor to a cost component. Exact for a percentage offer; a proportional split for a fixed-amount one. Returns
     * the component unchanged when {@code baseTotal} is zero.
     */
    private static Money scaleToFactor(Money component, Money finalTotal, Money baseTotal) {
        if (baseTotal.isZero() || component.isZero()) {
            return component;
        }
        BigDecimal scaled = component.amount().multiply(finalTotal.amount())
                .divide(baseTotal.amount(), component.currency().fractionDigits(), RoundingMode.HALF_UP);
        return Money.of(scaled, component.currency());
    }

    /** A total split across {@code pax} seats, rounded up so an advertised per-person is never below the actual. */
    private static Money perPerson(Money total, int pax) {
        if (pax <= 1) {
            return total;
        }
        BigDecimal each = total.amount().divide(BigDecimal.valueOf(pax), total.currency().fractionDigits(),
                RoundingMode.UP);
        return Money.of(each, total.currency());
    }

    @Override
    public Optional<DeparturePricing> priceDeparture(BookingRequest request, Instant now) {
        // The silent variant: swallow the specific unavailability reason and report "cannot price" as empty.
        try {
            return Optional.of(resolveDeparturePricing(request, now));
        } catch (BookingQuotationException unavailable) {
            return Optional.empty();
        }
    }

    /**
     * Resolve the commercials-side pricing for a departure, or throw the specific
     * {@link BookingQuotationException.DepartureUnavailable} reason it cannot be priced — checked most-specific
     * first: bad start time → stop-sale → no departure that day → not yet released → no price.
     */
    private DeparturePricing resolveDeparturePricing(BookingRequest request, Instant now) {
        String startTime = request.startTime();
        LocalDate departureDate = request.departureDate();

        LocalTime slot;
        try {
            slot = LocalTime.parse(startTime, HHMM);
        } catch (DateTimeParseException e) {
            throw new BookingQuotationException.InvalidStartTime(departureDate, startTime);
        }

        // Availability, most-specific reason first.
        if (stopSales.covers(departureDate, slot)) {
            throw new BookingQuotationException.StopSaled(departureDate, startTime);
        }
        if (schedules.producingScheduleId(departureDate, slot).isEmpty()) {
            // No active schedule runs this slot on this date at all — no trip / wrong start time.
            throw new BookingQuotationException.DepartureNotOffered(departureDate, startTime);
        }
        Optional<UUID> scheduleId = schedules.bookableScheduleId(departureDate, slot, now, zone);
        Schedules.SeatSupply supply = schedules.bookableSeats(departureDate, slot, now, zone);
        if (scheduleId.isEmpty() || supply.total() <= 0) {
            // Produced but not bookable now ⇒ the release / booking window has not opened yet.
            throw new BookingQuotationException.WithinReleaseWindow(departureDate, startTime);
        }

        // Admission: the party must fit the excursion's allowed size, and every child must be admitted (children
        // allowed at all, and each age at or above the minimum). Checked before seats — a party the product
        // refuses is refused even when the boat is empty.
        Party party = request.party();
        int pax = party.pax();
        if (!excursion.paxRange().covers(pax)) {
            throw new BookingQuotationException.PartyOutsidePaxRange(pax,
                    excursion.paxRange().minPax(), excursion.paxRange().maxPax());
        }
        var admission = excursion.childAdmission();
        List<Integer> refusedAges = party.childAges().stream()
                .filter(age -> !admission.childrenAllowed()
                        || (admission.minAge() != null && age < admission.minAge()))
                .toList();
        if (!refusedAges.isEmpty()) {
            throw new BookingQuotationException.ChildrenNotAdmitted(refusedAges,
                    admission.childrenAllowed(), admission.minAge());
        }

        // Availability: the whole party must fit within what is left of the produced seats once the seats
        // already sold (the excursionseats ledger, via the SoldSeats window) are taken off — per slot for
        // per-departure supply, per DAY for a pooled schedule's shared pool.
        int seats = remainingSeats(supply, soldSeats.window(departureDate, departureDate),
                departureDate, startTime);
        if (pax > seats) {
            throw new BookingQuotationException.NoAvailability(departureDate, startTime, pax, seats);
        }

        // Pricing: the winning rule per the config's conflict strategy, priced for the party.
        Optional<PriceRule> resolved = pricing.resolveRule(departureDate, request.bookingDate(), startTime, party,
                excursion.type(), config.conflict());
        if (resolved.isEmpty()) {
            throw new BookingQuotationException.NotPriced(departureDate, startTime);
        }
        PriceRule rule = resolved.get();
        Money base = rule.baseCost(party).orElseThrow(); // resolveRule only returns a rule that can price the party

        // Per-person rules expose a per-adult unit (child bands layered on above); group rules price the whole party.
        Money adultNet = null;
        Money groupNet = null;
        if (rule instanceof SharedPriceRule shared) {
            adultNet = shared.pricePerPerson();
        } else {
            groupNet = base;
        }

        // The best offer is resolved (for its id + saving) but NOT subtracted from the NET. Resolved here against
        // the rule's party base, which is what the calendar/pricing view wants; {@code bookingQuote} re-resolves it
        // against the assembled party net once child bands are applied (D1), because that is the figure the offer
        // saving is contractually subtracted from.
        Optional<AppliedOffer> offer =
                offers.bestOffer(base, departureDate, request.bookingDate(), startTime, config.offer());

        return new DeparturePricing(
                scheduleId.get(), seats, rule.id(), adultNet, groupNet,
                offer.map(AppliedOffer::offerId).orElse(null),
                offer.map(AppliedOffer::saving).orElse(null),
                excursion.currency());
    }

    @Override
    public BookingQuote bookingQuote(BookingRequest request, Instant now) {
        // Transfer is part of a required-transfer product: refuse to quote it without a chosen pickup area.
        if (excursion.transferRequirement().transferMandatory() && request.pickupAreaId() == null) {
            throw new BookingQuotationException.TransferAreaRequired(excursion.id());
        }
        // Resolve the pricing (throws the specific reason when the departure is unavailable), then layer policies.
        return assemble(resolveDeparturePricing(request, now), request);
    }

    /**
     * Layer the excursion-level policies on the commercials {@link DeparturePricing}: per-person excursions price
     * each adult at the unit and each child against the excursion children policy (uncovered ages pay the full
     * adult NET); group excursions carry the whole-party flat. Transfer is resolved + priced separately.
     */
    private BookingQuote assemble(DeparturePricing pricing, BookingRequest request) {
        Party party = request.party();
        Optional<ChildrenPolicy> childrenPolicy = excursion.excursionChildrenPolicy();

        List<BookingQuote.ChildFare> childFares = new ArrayList<>();
        Money adultNet;
        Money net;
        Optional<AppliedOffer> partyOffer;
        Money partySaving = null;
        if (pricing.adultNet() != null) {
            // Per-person: each adult pays the unit; each child pays their age band's share of it (full when
            // uncovered). The offer is resolved against the per-adult UNIT — the same base the rate calendar
            // quotes (reference party of 1) — never the party total: a FIXED_PRICE offer means "this price per
            // person" and a MINUS_PRICE "this much off each fare"; resolved against the party net they would
            // collapse the whole party to one seat's price / discount only once per booking. Child bands then
            // layer on the discounted unit (a child in a 50% band pays 50% of the offer price), exactly how the
            // calendar's perPersonFinal and the storefront's own arithmetic compose it. Percentage offers come
            // out the same either way (p% of every fare = p% of the party net), keeping the D1 guarantee: the
            // saving is measured against the child-banded fares, so it can never exceed the assembled net.
            adultNet = pricing.adultNet();
            partyOffer = offers.bestOffer(
                    adultNet, request.departureDate(), request.bookingDate(), request.startTime(), config.offer());
            Money discountedUnit = partyOffer.map(offer -> adultNet.subtract(offer.saving())).orElse(adultNet);
            net = adultNet.multiply(party.adults());
            Money discounted = discountedUnit.multiply(party.adults());
            for (int age : party.childAges()) {
                Optional<ChildAgeBand> band = childrenPolicy.flatMap(policy -> policy.bandFor(age));
                Money childNet = band.map(matched -> adultNet.percentage(matched.percentage())).orElse(adultNet);
                Money childDiscounted = band.map(matched -> discountedUnit.percentage(matched.percentage()))
                        .orElse(discountedUnit);
                childFares.add(new BookingQuote.ChildFare(age, band.orElse(null), childNet));
                net = net.add(childNet);
                discounted = discounted.add(childDiscounted);
            }
            if (partyOffer.isPresent()) {
                partySaving = net.subtract(discounted);
            }
        } else {
            // Group brackets: the whole party pays one flat bracket price; no per-adult/per-child split. The offer
            // applies to that flat (a fixed price is the whole group's price), matching the calendar's bracket rates.
            adultNet = null;
            net = pricing.groupNet();
            partyOffer = offers.bestOffer(
                    net, request.departureDate(), request.bookingDate(), request.startTime(), config.offer());
            partySaving = partyOffer.map(AppliedOffer::saving).orElse(null);
        }

        return new BookingQuote(
                excursion.id(),
                excursion.supplierId(),
                excursion.type(),
                pricing.currency(),
                request.departureDate(),
                request.bookingDate(),
                request.startTime(),
                party,
                pricing.scheduleId(),
                pricing.seats(),
                pricing.priceRuleId(),
                adultNet,
                List.copyOf(childFares),
                net,
                partyOffer.map(AppliedOffer::offerId).orElse(null),
                partySaving,
                excursion.transferRequirement(),
                excursion.confirmationMode(),
                resolveTransfer(party, request.pickupAreaId()),
                party.childAges().isEmpty() ? null : childrenPolicy.orElse(null),
                excursion.cancellationPolicy().orElse(null),
                zone);
    }

    /**
     * Resolve + price the transfer for the requested pickup area. {@code null} when no area was requested; an
     * {@link BookingQuote.Transfer#unavailable} marker when the area is not covered; otherwise the per-person
     * surcharge composed across the party (each adult pays the area cost; each child pays a share set by the
     * transfer children policy, or the full cost when their age is uncovered).
     */
    private BookingQuote.Transfer resolveTransfer(Party party, UUID pickupAreaId) {
        if (pickupAreaId == null) {
            return null; // no transfer requested (only reachable when transfer is not mandatory)
        }
        Optional<AreaTransfer> area = excursion.areaTransfer(pickupAreaId);
        if (area.isEmpty()) {
            return BookingQuote.Transfer.unavailable(pickupAreaId);
        }
        Money perPerson = area.get().cost();
        Optional<ChildrenPolicy> transferPolicy = excursion.transferChildrenPolicy();
        List<BookingQuote.ChildFare> childFares = new ArrayList<>();
        Money total = perPerson.multiply(party.adults());
        for (int age : party.childAges()) {
            Optional<ChildAgeBand> band = transferPolicy.flatMap(policy -> policy.bandFor(age));
            Money childCost = band.map(matched -> perPerson.percentage(matched.percentage())).orElse(perPerson);
            childFares.add(new BookingQuote.ChildFare(age, band.orElse(null), childCost));
            total = total.add(childCost);
        }
        return BookingQuote.Transfer.priced(pickupAreaId, perPerson, List.copyOf(childFares), total,
                party.childAges().isEmpty() ? null : transferPolicy.orElse(null),
                area.get().pickupWindow().earliestMinutes(), area.get().pickupWindow().latestMinutes());
    }

    /** {@code money × count} in the same currency. */
}
