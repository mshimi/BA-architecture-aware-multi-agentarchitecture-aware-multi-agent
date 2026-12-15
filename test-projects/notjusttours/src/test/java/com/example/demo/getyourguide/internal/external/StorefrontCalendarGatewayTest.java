package com.example.demo.getyourguide.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * The loopback calendar adapter: the storefront endpoint's JSON becomes departures, ranges wider than the
 * endpoint's three-month cap are fetched in chunks, a 404 (not live any more) is an empty answer, and the
 * live-check resolves id → slug purely over the public sitemap + detail endpoints (the sandbox rule:
 * this module imports no other module, so even the live-check speaks HTTP to our own storefront).
 */
class StorefrontCalendarGatewayTest {

    private static final String CALENDAR = """
            {"currency":"EUR","from":"2026-09-10","to":"2026-09-11","lastAvailableDate":null,"maxChildAge":11,
             "days":[
               {"date":"2026-09-10","departures":[
                 {"date":"2026-09-10","startTime":"07:00","status":"AVAILABLE","seats":12,"perPersonBase":60.0,"perPersonFinal":65.0,"groups":[]},
                 {"date":"2026-09-10","startTime":"13:00","status":"STOP_SALE"}]},
               {"date":"2026-09-11","departures":[
                 {"date":"2026-09-11","startTime":"07:00","status":"AVAILABLE","seats":null}]}
             ]}
            """;

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://catalog.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final StorefrontCalendarGateway gateway = new StorefrontCalendarGateway(builder.build(),
            Clock.fixed(Instant.parse("2026-09-07T12:00:00Z"), ZoneOffset.UTC));

    @Test
    void mapsTheStorefrontCalendarToDepartures() {
        server.expect(requestTo(Matchers.startsWith("http://catalog.test/api/public/live-excursions/pyramids/calendar")))
                .andExpect(queryParam("from", "2026-09-10"))
                .andExpect(queryParam("to", "2026-09-11"))
                .andRespond(withSuccess(CALENDAR, MediaType.APPLICATION_JSON));

        var days = gateway.departures("pyramids", LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 11));

        assertThat(days).hasSize(2);
        assertThat(days.get(0).date()).isEqualTo(LocalDate.of(2026, 9, 10));
        assertThat(days.get(0).departures()).containsExactly(
                new ExcursionCalendarGateway.Departure("07:00", true, 12),
                new ExcursionCalendarGateway.Departure("13:00", false, null));
        assertThat(days.get(1).departures()).containsExactly(new ExcursionCalendarGateway.Departure("07:00", true, null));
        server.verify();
    }

    @Test
    void aRangeBeyondThreeMonthsIsFetchedInChunks() {
        server.expect(requestTo(Matchers.containsString("from=2026-01-01&to=2026-04-01")))
                .andRespond(withSuccess("{\"days\":[{\"date\":\"2026-02-01\",\"departures\":[{\"startTime\":\"08:00\",\"status\":\"AVAILABLE\",\"seats\":3}]}]}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(Matchers.containsString("from=2026-04-02&to=2026-07-02")))
                .andRespond(withSuccess("{\"days\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(Matchers.containsString("from=2026-07-03&to=2026-08-15")))
                .andRespond(withSuccess("{\"days\":[{\"date\":\"2026-08-10\",\"departures\":[]}]}", MediaType.APPLICATION_JSON));

        var days = gateway.departures("pyramids", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 8, 15));

        assertThat(days).extracting(ExcursionCalendarGateway.Day::date)
                .containsExactly(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 8, 10));
        server.verify();
    }

    @Test
    void notLiveAnyMoreIsAnEmptyAnswer() {
        server.expect(requestTo(Matchers.containsString("/live-excursions/gone/calendar")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(gateway.departures("gone", LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 10))).isEmpty();
        server.verify();
    }

    @Test
    void theLiveCheckResolvesIdToSlugOverThePublicApiAndCachesIt() {
        var excursion = UUID.randomUUID();
        server.expect(requestTo("http://catalog.test/api/public/sitemap"))
                .andRespond(withSuccess("{\"excursions\":[{\"slug\":\"other\"},{\"slug\":\"pyramids\"}],\"destinations\":[]}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://catalog.test/api/public/live-excursions/other"))
                .andRespond(withSuccess("{\"id\":\"" + UUID.randomUUID() + "\",\"type\":\"SHARED\",\"slug\":\"other\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://catalog.test/api/public/live-excursions/pyramids"))
                .andRespond(withSuccess("{\"id\":\"" + excursion + "\",\"type\":\"PRIVATE\",\"slug\":\"pyramids\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(gateway.liveExcursion(excursion))
                .contains(new ExcursionCalendarGateway.LiveExcursion(excursion, "pyramids", true));
        // second lookup inside the sitemap TTL: answered from the caches, no further HTTP
        assertThat(gateway.liveExcursion(excursion))
                .contains(new ExcursionCalendarGateway.LiveExcursion(excursion, "pyramids", true));
        server.verify();
    }

    @Test
    void anIdTheSitemapDoesNotKnowIsNotLive() {
        server.expect(requestTo("http://catalog.test/api/public/sitemap"))
                .andRespond(withSuccess("{\"excursions\":[],\"destinations\":[]}", MediaType.APPLICATION_JSON));

        assertThat(gateway.liveExcursion(UUID.randomUUID())).isEmpty();
        server.verify();
    }
}
