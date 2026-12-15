package com.example.demo.transfers.internal.application.quote;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Area;
import com.example.demo.transfers.internal.application.quote.TransferQuote.BookingWindow;
import com.example.demo.transfers.internal.application.quote.TransferQuote.City;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Country;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Features;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Leg;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Option;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Place;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Price;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Route;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Supplier;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Vehicle;
import com.example.demo.transfers.internal.infrastructure.external.CurrencyGateway;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway.PlaceInfo;
import com.example.demo.transfers.internal.infrastructure.external.MarkupGateway;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway.ExtraInfo;
import com.example.demo.transfers.internal.queries.TransferLiveQueries;
import com.example.demo.transfers.internal.queries.TransferOptionView;
import com.example.demo.transfers.internal.web.storefront.inputs.TransferSearchInputs.Trip;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Application service for the public transfers storefront — the second layer the storefront controller delegates
 * to. It turns a journey request (passenger count, any selected extras, and one or two trips) into a priced quote,
 * owning both responsibilities:
 * <ul>
 *   <li><strong>Search</strong> — find the bookable transfers that serve each trip (by its locations, pickup
 *       date/time and required capacity).</li>
 *   <li><strong>Calculation</strong> — size the required capacity from the passengers plus the extras' pax-weight.</li>
 * </ul>
 *
 * <p>Resolves the extras' pax-weight and each trip's places (hotels), then searches the {@code LIVE} transfers
 * between their areas (cheapest-first, seating the required capacity), returning a nested {@link TransferQuote} —
 * one leg per requested trip, each echoing its start / target hotel (area → city → country) and its options.
 */
@Component
public class TransferQuoteService {

    private final TransferRefGateway transferRef;
    private final GeographyGateway geography;
    private final TransferLiveQueries transferLive;
    private final CurrencyGateway currencyGateway;
    private final MarkupGateway markupGateway;

    TransferQuoteService(TransferRefGateway transferRef, GeographyGateway geography,
            TransferLiveQueries transferLive, CurrencyGateway currencyGateway, MarkupGateway markupGateway) {
        this.transferRef = transferRef;
        this.geography = geography;
        this.transferLive = transferLive;
        this.currencyGateway = currencyGateway;
        this.markupGateway = markupGateway;
    }

    /**
     * Quote the requested journey: for each trip, echo its start / target hotel (with area → city → country) and
     * list the bookable {@code LIVE} transfers (cheapest-first) that seat the required capacity — the passengers
     * plus the pax-weight of the selected extras — at the trip's pickup date and time (each option's release lead
     * is applied to the hour). Each option's price is marked up by its supplier's platform markup, then converted
     * to the visitor's display {@code currency}.
     */
    public TransferQuote getAllAvailableTrips(int pax, List<UUID> extras, List<Trip> trips, Currency currency) {
        int requiredSeats = requiredSeats(pax, resolveExtras(extras));
        List<Leg> legs = (trips == null ? List.<Trip>of() : trips).stream()
                .map(trip -> leg(trip, requiredSeats, currency))
                .toList();
        return new TransferQuote(legs);
    }

    /** Build one journey leg: resolve both hotels and search the LIVE transfers between their areas. */
    private Leg leg(Trip trip, int requiredSeats, Currency currency) {
        PlaceInfo start = geography.place(trip.startLocation()).orElse(null);
        PlaceInfo target = geography.place(trip.targetLocation()).orElse(null);
        List<Option> options = options(start, target, requiredSeats, pickupAt(trip), currency);
        return new Leg(place(trip.startLocation(), start), place(trip.targetLocation(), target), trip.date(),
                trip.time(), options);
    }

    /** The bookable, cheapest-first options for a leg (empty if either place did not resolve to an area). */
    private List<Option> options(PlaceInfo start, PlaceInfo target, int requiredSeats, LocalDateTime pickupAt,
            Currency currency) {
        if (start == null || target == null) {
            return List.of();
        }
        List<TransferOptionView> found = transferLive.search(start.areaId(), target.areaId(), requiredSeats, pickupAt);
        // The platform markup per supplier for this leg's options, resolved in one call (no N+1).
        Map<UUID, BigDecimal> markups = markupGateway.transferMarkupPercents(
                found.stream().map(TransferOptionView::supplierId).toList());
        return found.stream().map(option -> toOption(option, currency, markups)).toList();
    }

    /**
     * The pickup instant used for the release / horizon check: the trip's date at its requested time. Both the
     * date and the time are required by the request ({@code @NotNull}), so this is always present.
     */
    private static LocalDateTime pickupAt(Trip trip) {
        return trip.date().atTime(trip.time());
    }

    /** The seats a vehicle must have: the passengers plus the rounded-up pax-weight of the selected extras. */
    private static int requiredSeats(int pax, List<ExtraInfo> extras) {
        double extrasWeight = extras.stream().mapToDouble(ExtraInfo::paxValue).sum();
        return (int) Math.ceil(pax + extrasWeight);
    }

    /**
     * Resolve each selected extra id to its info (pax-weight, active flag).
     *
     * <p>Two rules, and both exist because every error here runs in the <em>dangerous</em> direction: dropping
     * an extra lowers {@link #requiredSeats}, so more vehicles qualify — including ones with no room for what
     * the traveller said they were bringing.
     *
     * <ul>
     *   <li><b>An unknown id fails the search</b> rather than being skipped. Silently under-sizing a journey is
     *       the worst answer available; a refusal at least tells the traveller to choose again.
     *   <li><b>A withdrawn extra is still honoured.</b> Filtering to active here is the obvious change and the
     *       wrong one: somebody with a wheelchair selected in a tab opened before an admin retired that option
     *       would be quietly given a car that cannot take it. Withdrawing an extra stops it being
     *       <em>offered</em> — {@code TransferRefQueries.activeExtras} does that — and the traveller's need
     *       does not disappear because marketing changed the list.
     * </ul>
     */
    private List<ExtraInfo> resolveExtras(List<UUID> extras) {
        if (extras == null || extras.isEmpty()) {
            return List.of();
        }
        return extras.stream()
                .map(id -> transferRef.extra(id)
                        .orElseThrow(() -> new TransfersException.UnknownTransferExtra(id)))
                .toList();
    }

    /** The requested place with its ancestry; when it did not resolve, echo just the requested id. */
    private static Place place(UUID requestedId, PlaceInfo info) {
        if (info == null) {
            return new Place(requestedId, null, null, null, null);
        }
        return new Place(info.id(), info.name(),
                new Area(info.areaId(), info.areaName()),
                new City(info.cityId(), info.cityName()),
                new Country(info.countryId(), info.countryIso(), info.countryName()));
    }

    /**
     * Map a flat LIVE search row into the nested option shape: apply the supplier's platform markup to the NET
     * price, then convert the marked-up price to the visitor's display {@code currency}.
     */
    private Option toOption(TransferOptionView o, Currency currency, Map<UUID, BigDecimal> markups) {
        BigDecimal markupPercent = markups.getOrDefault(o.supplierId(), BigDecimal.ZERO);
        BigDecimal retail = o.price().add(o.price().multiply(markupPercent).movePointLeft(2));
        return new Option(
                o.tripId(),
                new Supplier(o.supplierName()),
                new Vehicle(o.vehicleMake(), o.vehicleModel(), o.vehicleCategory(), o.maxPax(), o.vehicleImageId(),
                        new Features(o.airConditioning(), o.wifi(), o.childSeat(), o.wheelchairAccessible())),
                new Route(o.startAreaName(), o.targetAreaName()),
                new Price(currencyGateway.convert(retail, o.currency(), currency), currency),
                o.cancellationPolicy(),
                new BookingWindow(o.horizonDays(), o.releaseHours()));
    }
}
