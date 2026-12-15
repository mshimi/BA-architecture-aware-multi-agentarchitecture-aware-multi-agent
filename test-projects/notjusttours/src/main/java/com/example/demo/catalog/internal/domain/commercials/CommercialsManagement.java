package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfig;
import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import java.util.UUID;

/**
 * The management (write / edit) view of an excursion's commercials — the surface the <strong>admin</strong> and
 * <strong>supplier platform</strong> depend on to set up the commercial offering: add / retire price rules,
 * schedules and stop-sales, publish and withdraw offers, and adjust the resolution config.
 *
 * <p>Implemented by {@link ExcursionCommercials}. Segregated from {@link Quoting} (interface segregation) so
 * editing code depends only on the management API, not the storefront quoting.
 *
 * <p>Ten commands in add/remove pairs — open/close a schedule, add/remove a stop-sale, introduce/retire a price
 * rule, launch/withdraw an offer — plus adjusting and resetting the config. The four "add" commands return the new
 * part's id; everything else mutates the assembled aggregate in place, and the caller persists it through
 * {@code CommercialsUseCase.save}.
 */
public interface CommercialsManagement {

    /**
     * Set the excursion's commercial config — creating its custom {@link CommercialConfig} if it only had the
     * defaults so far, overwriting (and re-activating) the existing one otherwise. The {@code conflict}/{@code
     * offer} resolution strategies plus the showcase "from" price settings: {@code referencePax} (the group size
     * a group-priced excursion is quoted for) and {@code rateWindowDays} (the rolling window it is scanned over).
     * A {@code null} field falls back to its default, so the resulting config is always usable.
     */
    void adjustConfig(ConflictStrategy conflict, OfferStrategy offer, Integer referencePax, Integer rateWindowDays);

    /**
     * Retire the excursion's custom config and go back to the default policy (cheapest price wins, best offer
     * applied). No-op if the excursion is already on the defaults.
     */
    void resetConfig();

    /**
     * Open (register) a new schedule for the excursion from validated {@code input} — defining when it runs and
     * how many seats each departure adds. Its seats add to any other active schedules' allotment. Returns the new
     * schedule's id.
     *
     * @throws CommercialsException.InvalidSchedule if any part of the input is invalid.
     */
    UUID openSchedule(ScheduleInput input);

    /**
     * Close (retire) the schedule with the given id — it is kept for history but its seats drop out of the
     * allotment. No-op if the schedule is already closed.
     *
     * @throws CommercialsException.ScheduleNotFound if the excursion has no schedule with that id.
     */
    void closeSchedule(UUID scheduleId);

    /**
     * Add a stop-sale from validated {@code input} — an explicit instruction to shut a set of departures the
     * schedules would otherwise open. Returns the new stop-sale's id.
     *
     * @throws CommercialsException.InvalidStopSale if any part of the input is invalid.
     */
    UUID addStopSale(StopSaleInput input);

    /**
     * Remove (lift) the stop-sale with the given id, re-opening the departures it shut — it is kept for the record
     * but no longer shuts anything. No-op if it is already inactive.
     *
     * @throws CommercialsException.StopSaleNotFound if the excursion has no stop-sale with that id.
     */
    void removeStopSale(UUID stopSaleId);

    /**
     * Introduce a new price rule from validated {@code input}, built in the excursion's own {@code type}
     * (per-person for Shared, group brackets for Private) and {@code currency}. Rules are never edited — changing
     * a price means introducing a new rule and retiring the old. Returns the new rule's id.
     *
     * @throws CommercialsException.InvalidPriceRule if any part of the input is invalid (including a structure that
     *     does not match the excursion's type).
     */
    UUID introducePriceRule(PriceRuleInput input);

    /**
     * Retire the price rule with the given id — it is kept as price history but no longer priced against. No-op if
     * it is already retired.
     *
     * @throws CommercialsException.PriceRuleNotFound if the excursion has no price rule with that id.
     */
    void retirePriceRule(UUID ruleId);

    /**
     * Launch a new offer from validated {@code input} — a discount on the customer gross price within a departure
     * / booking window, built in the excursion's currency. Returns the new offer's id.
     *
     * @throws CommercialsException.InvalidOffer if any part of the input is invalid.
     */
    UUID launchOffer(OfferInput input);

    /**
     * Withdraw the offer with the given id (a manual kill switch) — it is kept for the record but no longer
     * applies. No-op if it is already withdrawn.
     *
     * @throws CommercialsException.OfferNotFound if the excursion has no offer with that id.
     */
    void withdrawOffer(UUID offerId);
}
