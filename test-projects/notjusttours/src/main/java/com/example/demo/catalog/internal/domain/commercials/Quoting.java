package com.example.demo.catalog.internal.domain.commercials;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * The pricing (read / calculation) view of an excursion's commercials — the surface the <strong>public
 * storefront</strong> depends on to work out availability and rates: which departures run (schedules minus
 * stop-sales), how many seats they hold, and the applicable price rule for a party. It never mutates the
 * commercial setup.
 *
 * <p><strong>Amounts are supplier NET.</strong> The platform markup (from the {@code markup} module) is applied by
 * a higher layer at quote time — markup no longer lives in this aggregate — so everything returned here is the NET
 * the supplier is owed. Offers are <em>reflected</em> in the rate calendar (a before / after per-person pair) but
 * only their id is carried into a single booking's pricing.
 *
 * <p>Implemented by {@link ExcursionCommercials}. Segregated from {@link CommercialsManagement} (interface
 * segregation) so storefront code depends only on the quoting it needs, not the editing API.
 */
public interface Quoting {

    /**
     * Whether the excursion is published — i.e. offered to the public at all.
     *
     * <p>Quoting itself does not gate on it: the calling use case does, because only the caller knows whether it is
     * serving the storefront (must be published) or an admin preview (may quote a draft via
     * {@code QuotingRules.ignorePublished}). Exposed here so that check is possible without loading the editing
     * aggregate — it was previously delegated "upstream" by the domain and then enforced by nobody, which let anyone
     * who knew a slug price an unpublished excursion into a cart.
     */
    boolean isPublished();

    /**
     * The NET-priced rate calendar across {@code [from, to]} (inclusive) — one {@link RateCalendar.Day} per date
     * with at least one priceable departure, each carrying its per-person price (before and after the best offer),
     * the group brackets (for a group-priced excursion) and the resolving ids. Party-less: the winning rule is
     * picked with the config's reference party.
     *
     * <p>Quoted per the rules: {@code applyOffer} folds the best offer into the per-person final (otherwise final
     * equals base and no offer id is carried); {@code applyRelease} enforces the release / booking-window gating,
     * hiding not-yet-bookable departures (otherwise every produced departure shows); {@code bookingDate} is the
     * reference date the booking windows are checked against, and {@code now} the instant the release gating is
     * judged at — both handed in by a caller holding the application clock, because a domain aggregate reads no
     * clock of its own. Empty calendar when {@code from} is after {@code to} or nothing is sellable.
     */
    RateCalendar ratesForPeriod(LocalDate from, LocalDate to, boolean applyOffer, boolean applyRelease,
            LocalDate bookingDate, Instant now);

    /** The live customer view: offers applied, release enforced, quoted as of the caller's clock. */
    default RateCalendar ratesForPeriod(LocalDate from, LocalDate to, LocalDate today, Instant now) {
        return ratesForPeriod(from, to, true, true, today, now);
    }

    /**
     * The showcase "from" departure: the cheapest bookable departure (by its after-offer per-person price) across
     * the config's rolling rate window starting {@code from} (inclusive) — the single cheapest entry of
     * {@link #ratesForPeriod}, so it carries both the before / after per-person prices, the offer and the resolving
     * ids. Empty when nothing is sellable in that window.
     */
    Optional<RateCalendar.Departure> cheapestRate(LocalDate from, LocalDate bookingDate, Instant now);

    /**
     * The commercials-side {@link DeparturePricing} for a single booking — the resolved schedule / price rule /
     * offer ids, the bookable seats, and the supplier-NET per-unit price. Empty when the departure is not bookable
     * (no matching un-stopped schedule with capacity) or cannot be priced (no matching price rule) for the party.
     *
     * <p>Pricing only: the per-unit NET without the excursion-level policies. {@link #bookingQuote} layers those on.
     */
    Optional<DeparturePricing> priceDeparture(BookingRequest request, Instant now);

    /**
     * The fully-resolved {@link BookingQuote} for a single booking — the commercials {@link #priceDeparture}
     * pricing with the excursion-level policies layered on: each child's fare against the excursion children policy
     * (a child whose age no band covers pays the full adult NET), and the transfer surcharge for the requested
     * pickup area (each adult pays the area cost; each child a share set by the transfer children policy). The
     * excursion {@code net} excludes transfer; the transfer surcharge is carried separately on
     * {@link BookingQuote#transfer()}.
     *
     * <p>Unlike {@link #priceDeparture} (which is silent — empty when it cannot price), this always returns a quote
     * or throws a {@link BookingQuotationException} carrying the specific reason: a required-transfer booking with
     * no pickup area ({@link BookingQuotationException.TransferAreaRequired}), or an unbookable / unpriceable
     * departure — a {@link BookingQuotationException.DepartureUnavailable} (bad start time, no departure that day,
     * stop-sale, not yet released, sold out, or no price).
     */
    BookingQuote bookingQuote(BookingRequest request, Instant now);
}
