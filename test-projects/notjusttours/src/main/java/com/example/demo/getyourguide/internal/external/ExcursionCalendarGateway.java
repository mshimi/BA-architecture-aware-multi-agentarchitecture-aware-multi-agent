package com.example.demo.getyourguide.internal.external;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What this module needs to know about an excursion's sellable departures — the port the availability answer is
 * built on. Narrow on purpose: which excursion is live (and under which storefront slug), and for a date range
 * which departures exist, whether each is open, and how many seats it has left.
 *
 * <p>The catalog module publishes no in-process port for its rate calendar today (only {@code BookingPricing},
 * which prices one known slot, and the card / snapshot reads). Until it does, the implementation reaches the
 * calendar through the storefront's public endpoint; this interface is what keeps that a swap-out detail — the
 * use case, the wire mapping and the tests never know how the calendar was fetched.
 */
public interface ExcursionCalendarGateway {

    /** The excursion's storefront slug and kind when it is currently live; empty when it is not sellable. */
    Optional<LiveExcursion> liveExcursion(UUID excursionId);

    /**
     * The excursion's departures on {@code [from, to]} (inclusive dates): only days with departures, each
     * departure with its {@code HH:mm} start, whether it is open for sale and, when open, its remaining seats
     * ({@code null} = no seat limit). Departures closed by a stop-sale are returned with {@code open == false}.
     */
    List<Day> departures(String slug, LocalDate from, LocalDate to);

    record LiveExcursion(UUID excursionId, String slug, boolean pricedPerGroup) {
    }

    record Day(LocalDate date, List<Departure> departures) {
    }

    record Departure(String startTime, boolean open, Integer seats) {
    }
}
