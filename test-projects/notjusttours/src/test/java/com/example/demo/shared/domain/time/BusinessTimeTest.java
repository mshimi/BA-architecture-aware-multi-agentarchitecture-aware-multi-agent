package com.example.demo.shared.domain.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * The one conversion everything calendar-shaped stands on — a promo window's {@code bookingDate}, a
 * quote's {@code today}, the EXPIRE idempotency key's day. Pinned with fixed clocks so the app-wide
 * clock sweep can never quietly regress to server-local or UTC days.
 */
class BusinessTimeTest {

    @Test
    void aLateUtcEveningIsAlreadyTheNextBusinessDay() {
        // 23:30 UTC on the 1st is 01:30 (UTC+2, winter) or 02:30 (UTC+3, DST) on the 2nd in Cairo.
        Clock lateEvening = Clock.fixed(Instant.parse("2026-01-01T23:30:00Z"), ZoneOffset.UTC);

        assertThat(BusinessTime.today(lateEvening)).isEqualTo(LocalDate.parse("2026-01-02"));
        assertThat(BusinessTime.now(lateEvening)).isEqualTo(LocalDateTime.parse("2026-01-02T01:30:00"));
    }

    @Test
    void theClocksOwnZoneNeverLeaksIntoTheAnswer() {
        // Two clocks, same instant, different zones — the business answer must not care.
        Instant moment = Instant.parse("2026-06-15T10:00:00Z");
        Clock utc = Clock.fixed(moment, ZoneOffset.UTC);
        Clock tokyo = Clock.fixed(moment, java.time.ZoneId.of("Asia/Tokyo"));

        assertThat(BusinessTime.today(utc)).isEqualTo(BusinessTime.today(tokyo));
        assertThat(BusinessTime.now(utc)).isEqualTo(BusinessTime.now(tokyo));
        // Egypt re-observes DST since 2023: mid-June is UTC+3.
        assertThat(BusinessTime.now(utc)).isEqualTo(LocalDateTime.parse("2026-06-15T13:00:00"));
    }

    // ── The product's own zone ───────────────────────────────────────────────────────────────────────

    @Test
    void aProductsZoneIsReadInsteadOfTheBusinessesWhenOneIsGiven() {
        Clock moment = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);

        // Same instant, three different local answers — which is the entire point of carrying a zone.
        assertThat(BusinessTime.now(moment)).isEqualTo(LocalDateTime.parse("2026-06-15T13:00:00"));
        assertThat(BusinessTime.now(moment, ZoneId.of("Africa/Cairo")))
                .isEqualTo(LocalDateTime.parse("2026-06-15T13:00:00"));
        assertThat(BusinessTime.now(moment, ZoneId.of("Europe/Madrid")))
                .isEqualTo(LocalDateTime.parse("2026-06-15T12:00:00"));
        assertThat(BusinessTime.now(moment, ZoneId.of("Atlantic/Reykjavik")))
                .isEqualTo(LocalDateTime.parse("2026-06-15T10:00:00"));
    }

    /**
     * A null zone must answer, not throw. The callers are deadline checks on live bookings — a booking sold
     * before zones existed has none, and refusing to answer would turn that into a failed cancellation rather
     * than the Cairo answer it has always had.
     */
    @Test
    void anAbsentZoneFallsBackToTheBusinessesOwn() {
        Clock moment = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);

        assertThat(BusinessTime.now(moment, null)).isEqualTo(BusinessTime.now(moment));
        assertThat(BusinessTime.today(moment, null)).isEqualTo(BusinessTime.today(moment));
    }

    @Test
    void aZoneCanPutTheProductOnADifferentCalendarDayFromTheBusiness() {
        // 22:30 UTC: already the 2nd in Cairo (UTC+2 in January), still the 1st in Madrid (UTC+1).
        Clock lateEvening = Clock.fixed(Instant.parse("2026-01-01T22:30:00Z"), ZoneOffset.UTC);

        assertThat(BusinessTime.today(lateEvening)).isEqualTo(LocalDate.parse("2026-01-02"));
        assertThat(BusinessTime.today(lateEvening, ZoneId.of("Europe/Madrid")))
                .isEqualTo(LocalDate.parse("2026-01-01"));
    }

    // ── instantAt: the wall-clock → moment direction, which is what anchors a departure ──────────────

    @Test
    void aWallClockDepartureResolvesToADifferentInstantInEachZone() {
        LocalDateTime nineInTheMorning = LocalDateTime.parse("2026-06-15T09:00:00");

        // Cairo is UTC+3 in June, Madrid UTC+2 — so "09:00 where it departs from" is an hour apart.
        assertThat(BusinessTime.instantAt(nineInTheMorning, ZoneId.of("Africa/Cairo")))
                .isEqualTo(Instant.parse("2026-06-15T06:00:00Z"));
        assertThat(BusinessTime.instantAt(nineInTheMorning, ZoneId.of("Europe/Madrid")))
                .isEqualTo(Instant.parse("2026-06-15T07:00:00Z"));
        assertThat(BusinessTime.instantAt(nineInTheMorning, null))
                .isEqualTo(BusinessTime.instantAt(nineInTheMorning, BusinessTime.ZONE));
    }

    /**
     * The two awkward days of the year, asserted rather than assumed — a lead-time cutoff that silently moves
     * by an hour twice a year is exactly the bug per-product zones exist to prevent, and it is invisible without
     * a test that crosses a transition.
     *
     * <p>Egypt springs forward at 00:00 on the last Friday of April (so 00:00–00:59 does not exist that day) and
     * falls back at 00:00 on the last Thursday of October (so 23:00–23:59 the previous day happens twice).
     */
    @Test
    void aDepartureInsideADstTransitionResolvesTheConservativeWay() {
        ZoneId cairo = ZoneId.of("Africa/Cairo");

        // 2026-04-24 00:30 never happens in Cairo: the clocks jump 00:00 → 01:00. atZone pushes it forward by
        // the gap, so the moment is 01:30 local = 22:30Z the day before, not an hour earlier.
        assertThat(BusinessTime.instantAt(LocalDateTime.parse("2026-04-24T00:30:00"), cairo))
                .isEqualTo(Instant.parse("2026-04-23T22:30:00Z"));

        // 2026-10-29 23:30 happens twice (23:00 repeats). The EARLIER of the two is chosen, which makes any
        // cutoff counted back from it fire no later than a customer reading the wall clock would expect.
        assertThat(BusinessTime.instantAt(LocalDateTime.parse("2026-10-29T23:30:00"), cairo))
                .isEqualTo(Instant.parse("2026-10-29T20:30:00Z"));
    }
}
