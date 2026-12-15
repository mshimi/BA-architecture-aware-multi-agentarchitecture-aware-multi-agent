package com.example.demo.catalog.internal.domain.commercials.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The lead-time cutoff, read in the excursion's own zone.
 *
 * <p>This is the one place in {@code catalog} where the wrong zone <strong>sells a seat that should already be
 * closed</strong>. A schedule's start time is wall clock ("09:00"), the lead is a duration ("closes 6 hours
 * before"), and turning the first into a moment needs a zone. Anchor it in Cairo for a product running in Madrid
 * and the window stays open an extra hour past its real cutoff.
 */
class ScheduleZoneTest {

    private static final UUID EXCURSION_ID = UUID.randomUUID();
    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    /** A daily schedule at 09:00 that closes {@code leadHours} before each departure. */
    private static Schedule dailyAtNine(int leadHours) {
        return Schedule.create(EXCURSION_ID, new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), null, null, List.of("09:00"),
                CapacityKind.PER_DEPARTURE, 10, leadHours, null));
    }

    /**
     * Mid-June: Cairo is UTC+3, Madrid UTC+2. A 09:00 departure is therefore 06:00Z in Cairo and 07:00Z in
     * Madrid — one hour apart — so a six-hour lead closes at 00:00Z and 01:00Z respectively.
     *
     * <p>At 00:30Z the Cairo product is shut and the Madrid one is still open. Same schedule, same instant, and
     * the only thing separating them is the zone.
     */
    @Test
    void theSameScheduleClosesAnHourApartInTwoZones() {
        Schedule schedule = dailyAtNine(6);
        LocalDate date = LocalDate.parse("2026-06-15");
        LocalTime nine = LocalTime.parse("09:00");
        Instant halfPastMidnightUtc = Instant.parse("2026-06-15T00:30:00Z");

        assertThat(schedule.seatsFor(date, nine, halfPastMidnightUtc, CAIRO))
                .as("Cairo departs 06:00Z, so a 6h lead closed at 00:00Z — half an hour ago")
                .isEqualTo(OptionalInt.empty());
        assertThat(schedule.seatsFor(date, nine, halfPastMidnightUtc, MADRID))
                .as("Madrid departs 07:00Z, so a 6h lead closes at 01:00Z — still half an hour to go")
                .isEqualTo(OptionalInt.of(10));
    }

    /** The exact edge, from both sides, so the boundary is pinned rather than approximately right. */
    @Test
    void theCutoffIsInclusiveOfTheMomentItOpensAndExclusiveAfterIt() {
        Schedule schedule = dailyAtNine(6);
        LocalDate date = LocalDate.parse("2026-06-15");
        LocalTime nine = LocalTime.parse("09:00");

        // Cairo: departure 06:00Z, lead 6h → the last bookable instant is exactly 00:00:00Z.
        assertThat(schedule.seatsFor(date, nine, Instant.parse("2026-06-15T00:00:00Z"), CAIRO))
                .isEqualTo(OptionalInt.of(10));
        assertThat(schedule.seatsFor(date, nine, Instant.parse("2026-06-15T00:00:01Z"), CAIRO))
                .isEqualTo(OptionalInt.empty());
    }

    /**
     * The regression guard for every excursion that exists today: passing the business zone must produce exactly
     * what the code did before zones, when {@code BusinessTime.ZONE} was hard-coded here.
     */
    @Test
    void theBusinessZoneBehavesExactlyAsTheHardCodedConstantDid() {
        Schedule schedule = dailyAtNine(6);
        LocalDate date = LocalDate.parse("2026-06-15");
        LocalTime nine = LocalTime.parse("09:00");
        Instant probe = Instant.parse("2026-06-15T00:30:00Z");

        assertThat(schedule.seatsFor(date, nine, probe, BusinessTime.ZONE))
                .isEqualTo(schedule.seatsFor(date, nine, probe, CAIRO));
    }

    /**
     * A departure on the spring-forward day, where 00:00–00:59 does not exist in Cairo. The cutoff must still
     * land on a real moment rather than throwing or silently sliding an hour — this is the case that goes
     * unnoticed for six months and then refunds somebody who should have been inside the fee.
     */
    @Test
    void aDepartureOnADstTransitionDayStillHasASaneCutoff() {
        // Egypt springs forward at 00:00 on 2026-04-24. A 09:00 departure that day is 06:00Z (UTC+3 by then).
        Schedule schedule = dailyAtNine(6);
        LocalDate transitionDay = LocalDate.parse("2026-04-24");
        LocalTime nine = LocalTime.parse("09:00");

        assertThat(schedule.seatsFor(transitionDay, nine, Instant.parse("2026-04-24T00:00:00Z"), CAIRO))
                .isEqualTo(OptionalInt.of(10));
        assertThat(schedule.seatsFor(transitionDay, nine, Instant.parse("2026-04-24T00:00:01Z"), CAIRO))
                .isEqualTo(OptionalInt.empty());
    }
}
