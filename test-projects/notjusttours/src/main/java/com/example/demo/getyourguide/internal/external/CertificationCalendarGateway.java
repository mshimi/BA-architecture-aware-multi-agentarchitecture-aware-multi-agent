package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.config.GygProperties;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * The certification sandbox's calendar — the one seam that lets GetYourGuide's portal self-tests run against
 * hardcoded products with no live excursion behind them.
 *
 * <p>Two excursion ids are reserved for certification (fixed values no platform excursion will ever mint).
 * When {@code app.getyourguide.certification.enabled} is on, this decorator answers for them itself: they are
 * always live, and every open day carries the same two departures ({@value #MORNING} and {@value #AFTERNOON},
 * each with {@value #SEATS_PER_DEPARTURE} seats). The {@value #BLACKOUT_FROM_DAY}th through the
 * {@value #BLACKOUT_TO_DAY}th of every month is closed — no departures at all — so the portal's "dates your
 * product is NOT available" field always has a valid range to point at, whatever month certification runs in.
 * Everything else — and everything, when the flag is off — is delegated untouched to the real
 * {@link StorefrontCalendarGateway}.
 *
 * <p>The synthetic seats are only the calendar's side of the arithmetic: {@code DepartureLookup} still
 * subtracts this module's own holds and bookings, so a certification booking genuinely lowers the vacancies
 * the next {@code get-availabilities} reports — which is exactly what the portal's flow test verifies.
 */
@Component
@Primary
public class CertificationCalendarGateway implements ExcursionCalendarGateway {

    /** The excursion the per-individual certification product sells. */
    public static final UUID INDIVIDUAL_EXCURSION = UUID.fromString("00000000-0000-4000-8000-000000000001");
    /** The excursion the per-group certification product sells. */
    public static final UUID GROUP_EXCURSION = UUID.fromString("00000000-0000-4000-8000-000000000002");
    /** The excursion the add-ons certification product sells (per individual, with fixed add-ons). */
    public static final UUID ADDONS_EXCURSION = UUID.fromString("00000000-0000-4000-8000-000000000003");

    static final String INDIVIDUAL_SLUG = "gyg-certification-individual";
    static final String GROUP_SLUG = "gyg-certification-group";
    static final String ADDONS_SLUG = "gyg-certification-addons";
    static final String MORNING = "08:00";
    static final String AFTERNOON = "14:00";
    static final int SEATS_PER_DEPARTURE = 10;

    /** The monthly blackout — these days of every month have no availability. */
    static final int BLACKOUT_FROM_DAY = 20;
    static final int BLACKOUT_TO_DAY = 27;

    /** However wide the asked range, the synthetic calendar answers at most this many days. */
    static final int MAX_DAYS = 400;

    private final StorefrontCalendarGateway storefront;
    private final boolean enabled;

    CertificationCalendarGateway(StorefrontCalendarGateway storefront, GygProperties properties) {
        this.storefront = storefront;
        this.enabled = properties.certification().enabled();
    }

    @Override
    public Optional<LiveExcursion> liveExcursion(UUID excursionId) {
        if (enabled && INDIVIDUAL_EXCURSION.equals(excursionId)) {
            return Optional.of(new LiveExcursion(INDIVIDUAL_EXCURSION, INDIVIDUAL_SLUG, false));
        }
        if (enabled && GROUP_EXCURSION.equals(excursionId)) {
            return Optional.of(new LiveExcursion(GROUP_EXCURSION, GROUP_SLUG, true));
        }
        if (enabled && ADDONS_EXCURSION.equals(excursionId)) {
            return Optional.of(new LiveExcursion(ADDONS_EXCURSION, ADDONS_SLUG, false));
        }
        return storefront.liveExcursion(excursionId);
    }

    @Override
    public List<Day> departures(String slug, LocalDate from, LocalDate to) {
        if (!enabled || (!INDIVIDUAL_SLUG.equals(slug) && !GROUP_SLUG.equals(slug) && !ADDONS_SLUG.equals(slug))) {
            return storefront.departures(slug, from, to);
        }
        var last = to.isAfter(from.plusDays(MAX_DAYS - 1)) ? from.plusDays(MAX_DAYS - 1) : to;
        return from.datesUntil(last.plusDays(1))
                .filter(date -> date.getDayOfMonth() < BLACKOUT_FROM_DAY || date.getDayOfMonth() > BLACKOUT_TO_DAY)
                .map(date -> new Day(date, List.of(
                        new Departure(MORNING, true, SEATS_PER_DEPARTURE),
                        new Departure(AFTERNOON, true, SEATS_PER_DEPARTURE))))
                .toList();
    }
}
