package com.example.demo.getyourguide.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.demo.getyourguide.internal.config.GygProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * The certification decorator: with the flag on, the two reserved excursion ids are live with the synthetic
 * two-departures-a-day calendar and no HTTP happens; anything else — and everything with the flag off — goes
 * to the real storefront gateway untouched.
 */
class CertificationCalendarGatewayTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://catalog.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final StorefrontCalendarGateway storefront = new StorefrontCalendarGateway(builder.build(),
            Clock.fixed(Instant.parse("2026-09-07T12:00:00Z"), ZoneOffset.UTC));

    private CertificationCalendarGateway gateway(boolean enabled) {
        return new CertificationCalendarGateway(storefront, new GygProperties("", null, null, null, null, null, null,
                new GygProperties.Certification(enabled), null, null));
    }

    @Test
    void theReservedExcursionsAreLiveWithoutAnyHttp() {
        var gateway = gateway(true);

        assertThat(gateway.liveExcursion(CertificationCalendarGateway.INDIVIDUAL_EXCURSION))
                .contains(new ExcursionCalendarGateway.LiveExcursion(
                        CertificationCalendarGateway.INDIVIDUAL_EXCURSION, "gyg-certification-individual", false));
        assertThat(gateway.liveExcursion(CertificationCalendarGateway.GROUP_EXCURSION))
                .contains(new ExcursionCalendarGateway.LiveExcursion(
                        CertificationCalendarGateway.GROUP_EXCURSION, "gyg-certification-group", true));
        server.verify();
    }

    @Test
    void everyOpenDayCarriesTheSameTwoDepartures() {
        var days = gateway(true).departures("gyg-certification-individual",
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3));

        assertThat(days).extracting(ExcursionCalendarGateway.Day::date)
                .containsExactly(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 3));
        assertThat(days).allSatisfy(day -> assertThat(day.departures()).containsExactly(
                new ExcursionCalendarGateway.Departure("08:00", true, 10),
                new ExcursionCalendarGateway.Departure("14:00", true, 10)));
        server.verify();
    }

    @Test
    void theTwentiethThroughTheTwentySeventhOfEveryMonthIsClosed() {
        var days = gateway(true).departures("gyg-certification-individual",
                LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 28));

        assertThat(days).extracting(ExcursionCalendarGateway.Day::date)
                .containsExactly(LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 28));

        assertThat(gateway(true).departures("gyg-certification-group",
                LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 27))).isEmpty();
    }

    @Test
    void aRealExcursionStillGoesToTheStorefront() {
        server.expect(requestTo(Matchers.containsString("/live-excursions/pyramids/calendar")))
                .andRespond(withSuccess("{\"days\":[]}", MediaType.APPLICATION_JSON));

        assertThat(gateway(true).departures("pyramids", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 1)))
                .isEmpty();
        server.verify();
    }

    @Test
    void withTheFlagOffTheReservedIdsAreOrdinaryUnknownExcursions() {
        server.expect(requestTo("http://catalog.test/api/public/sitemap"))
                .andRespond(withSuccess("{\"excursions\":[],\"destinations\":[]}", MediaType.APPLICATION_JSON));

        assertThat(gateway(false).liveExcursion(CertificationCalendarGateway.INDIVIDUAL_EXCURSION)).isEmpty();
        server.verify();
    }

    @Test
    void theSyntheticCalendarIsCappedNotEndless() {
        var from = LocalDate.of(2026, 1, 1);

        var days = gateway(true).departures("gyg-certification-group", from, LocalDate.of(2036, 1, 1));

        var openDaysInsideTheCap = from.datesUntil(from.plusDays(CertificationCalendarGateway.MAX_DAYS))
                .filter(d -> d.getDayOfMonth() < 20 || d.getDayOfMonth() > 27).count();
        assertThat(days).hasSize((int) openDaysInsideTheCap);
        assertThat(days.get(0).date()).isEqualTo(from);
        assertThat(days.get(days.size() - 1).date())
                .isBeforeOrEqualTo(from.plusDays(CertificationCalendarGateway.MAX_DAYS - 1));
    }
}
