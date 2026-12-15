package com.example.demo.transfers.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The booking window's edges, pinned with a fixed clock — the point of transfers Q1. The rule used to
 * live as two private copies each reading its own server-local clock; the window's edges now sit on
 * Hurghada wall time, and these are the tests that could not be written before.
 */
class BookingWindowTest {

    /** 22:30 UTC on the 1st — already 00:30 on the 2nd in Hurghada. The zone IS the test. */
    private static final Instant LATE_EVENING_UTC = Instant.parse("2026-08-01T22:30:00Z");
    private static final Clock FIXED = Clock.fixed(LATE_EVENING_UTC, java.time.ZoneOffset.UTC);

    private static TransferOptionView option(int horizonDays, int releaseHours) {
        return new TransferOptionView(UUID.randomUUID(), UUID.randomUUID(), "s", "m", "m",
                null, 4, null, false, false, false, false, "a", "b",
                java.math.BigDecimal.TEN, com.example.demo.shared.domain.money.Currency.EUR, null,
                horizonDays, releaseHours, "Africa/Cairo");
    }

    @Test
    void theWindowOpensAtNowPlusReleaseHoursExactly() {
        LocalDateTime now = BusinessTime.now(FIXED);   // 2026-08-02T00:30 Cairo
        TransferOptionView option = option(30, 24);

        assertThat(BookingWindow.bookableAt(option, now, now.plusHours(24))).isTrue();          // the edge
        assertThat(BookingWindow.bookableAt(option, now, now.plusHours(24).minusMinutes(1))).isFalse();
    }

    @Test
    void theHorizonCountsCalendarDaysFromTheBusinessDay() {
        LocalDateTime now = BusinessTime.now(FIXED);
        TransferOptionView option = option(30, 0);

        // now.toLocalDate() is Aug 2 IN CAIRO (still Aug 1 in UTC) — the horizon must count from there.
        assertThat(now.toLocalDate()).isEqualTo(java.time.LocalDate.parse("2026-08-02"));
        assertThat(BookingWindow.bookableAt(option, now,
                LocalDateTime.parse("2026-09-01T23:59:00"))).isTrue();    // day 30, last minute
        assertThat(BookingWindow.bookableAt(option, now,
                LocalDateTime.parse("2026-09-02T00:01:00"))).isFalse();   // day 31
    }
}
