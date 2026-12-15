package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.bracket;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.commercials;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.config;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.eur;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.groupRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.percentageOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Generates readable input / output JSON samples for the {@code Quoting} read model into
 * {@code docs/quoting-samples/}, so the calendar / cheapest / booking-pricing data can be inspected by eye. Each
 * scenario runs the real aggregate, asserts the load-bearing numbers, and writes {@code {input, query, output}}.
 * Not a persistence test — the samples are documentation that is guaranteed to match the code that produced them.
 */
class QuotingDataSamplesTest {

    private static final Path DIR = Path.of("docs", "quoting-samples");
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            // Money's isZero()/isPositive()/isNegative() would otherwise leak as boolean properties.
            .changeDefaultVisibility(vc -> vc.withIsGetterVisibility(JsonAutoDetect.Visibility.NONE))
            .build();

    // 30 days out clears the schedule's default 7-day booking lead, so departures are bookable.
    private static final LocalDate FROM = LocalDate.now().plusDays(30);

    @Test
    void sharedCalendarWithOffer() throws IOException {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(10, FROM)), defaults());

        RateCalendar output = com.ratesForPeriod(FROM, FROM.plusDays(2), TestTime.TODAY, TestTime.NOW);

        RateCalendar.Departure first = output.days().get(0).departures().get(0);
        assertThat(output.days()).hasSize(3);
        assertThat(first.perPersonBase()).isEqualTo(eur("50.00"));
        assertThat(first.perPersonFinal()).isEqualTo(eur("45.00"));

        write("shared-calendar-with-offer",
                "ratesForPeriod for a Shared excursion (per-person rule) with a 10% offer over a 3-day range.",
                sharedInput("50.00", Map.of("kind", "PERCENTAGE_DISCOUNT", "percent", 10)),
                query("ratesForPeriod", Map.of("from", FROM.toString(), "to", FROM.plusDays(2).toString())),
                output);
    }

    @Test
    void privateCalendarWithBrackets() throws IOException {
        ExcursionCommercials com = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(FROM, bracket(1, 4, "200.00"), bracket(5, 10, "350.00"))),
                List.of(dailySchedule(8, "10:00")), List.of(), List.of(),
                config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30));

        RateCalendar output = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW);

        RateCalendar.Departure departure = output.days().get(0).departures().get(0);
        assertThat(departure.perPersonBase()).isEqualTo(eur("50.00")); // 200.00 ÷ referencePax 4
        assertThat(departure.groups()).hasSize(2);

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("excursionType", "PRIVATE");
        input.put("currency", "EUR");
        input.put("schedules", List.of(scheduleDesc("DAILY", List.of("10:00"), 8)));
        input.put("priceRules", List.of(Map.of("kind", "GROUP_BRACKETS", "from", FROM.toString(),
                "brackets", List.of(Map.of("paxFrom", 1, "paxTo", 4, "basePrice", "200.00", "pricePerPerson", "0.00"),
                        Map.of("paxFrom", 5, "paxTo", 10, "basePrice", "350.00", "pricePerPerson", "0.00")))));
        input.put("offers", List.of());
        input.put("config", Map.of("conflict", "CHEAPEST_FIRST", "offer", "APPLY_BEST",
                "referencePax", 4, "rateWindowDays", 30));

        write("private-calendar-with-brackets",
                "ratesForPeriod for a Private excursion: the per-person headline (referencePax bracket ÷ pax) "
                        + "plus every group bracket.",
                input,
                query("ratesForPeriod", Map.of("from", FROM.toString(), "to", FROM.toString())),
                output);
    }

    @Test
    void cheapestFromPrice() throws IOException {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(10, FROM)), defaults());

        RateCalendar.Departure output = com.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW).orElseThrow();

        assertThat(output.perPersonBase()).isEqualTo(eur("50.00"));
        assertThat(output.perPersonFinal()).isEqualTo(eur("45.00"));

        write("cheapest-from-price",
                "cheapestRate: the single cheapest departure (by after-offer per-person) across the config's "
                        + "rate window — the storefront 'from' price (list + discounted).",
                sharedInput("50.00", Map.of("kind", "PERCENTAGE_DISCOUNT", "percent", 10)),
                query("cheapestRate", Map.of("from", FROM.toString(), "rateWindowDays", 30)),
                output);
    }

    @Test
    void priceOneSharedBooking() throws IOException {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(10, FROM)), defaults());

        BookingRequest request = new BookingRequest(FROM, LocalDate.now(), "09:00", new Party(2, List.of()), null);
        DeparturePricing output = com.priceDeparture(request, TestTime.NOW).orElseThrow();

        assertThat(output.adultNet()).isEqualTo(eur("50.00"));
        assertThat(output.offerSaving()).isEqualTo(eur("10.00"));

        write("price-one-shared-booking",
                "priceDeparture: the NET pricing for one Shared booking (2 adults). The offer id + saving are "
                        + "resolved but the NET is not discounted.",
                sharedInput("50.00", Map.of("kind", "PERCENTAGE_DISCOUNT", "percent", 10)),
                query("priceDeparture", Map.of("departureDate", FROM.toString(), "bookingDate",
                        LocalDate.now().toString(), "startTime", "09:00", "party",
                        Map.of("adults", 2, "childAges", List.of()))),
                output);
    }

    @Test
    void priceOnePrivateBooking() throws IOException {
        ExcursionCommercials com = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(FROM, bracket(1, 4, "200.00"))), List.of(dailySchedule(8, "10:00")), List.of(),
                List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30));

        BookingRequest request = new BookingRequest(FROM, LocalDate.now(), "10:00", new Party(3, List.of()), null);
        DeparturePricing output = com.priceDeparture(request, TestTime.NOW).orElseThrow();

        assertThat(output.groupNet()).isEqualTo(eur("200.00"));
        assertThat(output.adultNet()).isNull();

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("excursionType", "PRIVATE");
        input.put("currency", "EUR");
        input.put("schedules", List.of(scheduleDesc("DAILY", List.of("10:00"), 8)));
        input.put("priceRules", List.of(Map.of("kind", "GROUP_BRACKETS", "from", FROM.toString(),
                "brackets", List.of(Map.of("paxFrom", 1, "paxTo", 4, "basePrice", "200.00", "pricePerPerson", "0.00")))));
        input.put("offers", List.of());
        input.put("config", Map.of("conflict", "CHEAPEST_FIRST", "offer", "APPLY_BEST",
                "referencePax", 4, "rateWindowDays", 30));

        write("price-one-private-booking",
                "priceDeparture: the NET pricing for one Private booking (party of 3) — the whole-group flat "
                        + "price of the covering bracket.",
                input,
                query("priceDeparture", Map.of("departureDate", FROM.toString(), "bookingDate",
                        LocalDate.now().toString(), "startTime", "10:00", "party",
                        Map.of("adults", 3, "childAges", List.of()))),
                output);
    }

    // ── helpers ──────────────────────────────────────────────────────────────────────────────────────────

    private static Map<String, Object> sharedInput(String pricePerPerson, Map<String, Object> offer) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("excursionType", "SHARED");
        input.put("currency", "EUR");
        input.put("schedules", List.of(scheduleDesc("DAILY", List.of("09:00"), 20)));
        input.put("priceRules",
                List.of(Map.of("kind", "PER_PERSON", "pricePerPerson", pricePerPerson, "from", FROM.toString())));
        input.put("offers", offer == null ? List.of() : List.of(offer));
        input.put("config", Map.of("conflict", "CHEAPEST_FIRST", "offer", "APPLY_BEST",
                "referencePax", 1, "rateWindowDays", 30));
        return input;
    }

    private static Map<String, Object> scheduleDesc(String pattern, List<String> startTimes, int seats) {
        return Map.of("pattern", pattern, "startTimes", startTimes, "seats", seats, "capacity", "PER_DEPARTURE",
                "bookingLeadHours", 168);
    }

    private static Map<String, Object> query(String method, Map<String, Object> params) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("method", method);
        query.put("params", params);
        return query;
    }

    /**
     * Writes the sample only when explicitly asked ({@code mvn test -Dsamples.write=true}). The assertions in
     * each scenario run either way — they are the actual test. The samples embed dates derived from
     * {@link LocalDate#now()}, so writing them on every build left five modified files in the working tree
     * daily, which then got swept into unrelated commits (same class of problem as {@code SchemaExportTest}).
     */
    private static void write(String name, String description, Object input, Object query, Object output)
            throws IOException {
        if (!Boolean.getBoolean("samples.write")) {
            return;
        }
        Map<String, Object> sample = new LinkedHashMap<>();
        sample.put("scenario", name);
        sample.put("description", description);
        sample.put("input", input);
        sample.put("query", query);
        sample.put("output", output);
        Files.createDirectories(DIR);
        Files.writeString(DIR.resolve(name + ".json"), JSON.writeValueAsString(sample));
    }
}
