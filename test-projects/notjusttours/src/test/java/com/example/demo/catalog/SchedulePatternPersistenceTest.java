package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleStatus;
import jakarta.persistence.EntityManager;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The embedded {@code Pattern} value object on {@link Schedule}: proves the recurrence data (kind + weekdays +
 * interval + dates) round-trips through its columns against a real PostgreSQL (Testcontainers), and that the VO
 * validates the weekdays against the kind (a WEEKLY pattern with no weekdays is rejected).
 */
@SpringBootTest
class SchedulePatternPersistenceTest {

    @Autowired
    EntityManager em;

    @Test
    @Transactional
    void weeklyPatternRoundTripsWeekdaysAndInterval() {
        Schedule schedule = Schedule.create(UUID.randomUUID(), input(
                PatternKind.WEEKLY, Set.of(DayOfWeek.FRIDAY, DayOfWeek.MONDAY), 2, List.of(),
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 9, 30)));
        UUID id = schedule.id();
        em.persist(schedule);
        em.flush();
        em.clear();

        Schedule loaded = em.find(Schedule.class, id);
        assertThat(loaded.pattern().kind()).isEqualTo(PatternKind.WEEKLY);
        assertThat(loaded.weekdays()).containsExactly(DayOfWeek.MONDAY, DayOfWeek.FRIDAY); // canonical Mon→Sun order
        assertThat(loaded.interval()).isEqualTo(2);
        assertThat(loaded.explicitDates()).isEmpty();
        // the embedded Season round-trips, and the status enum defaults to ACTIVE
        assertThat(loaded.season().from()).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(loaded.season().until()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(loaded.status()).isEqualTo(ScheduleStatus.ACTIVE);
        assertThat(loaded.isActive()).isTrue();
        // the embedded BookingWindow (lead time + horizon) round-trips
        assertThat(loaded.bookingWindow().leadHours()).isEqualTo(48);
        assertThat(loaded.horizonDays()).contains(90);
    }

    @Test
    @Transactional
    void explicitDatesPatternRoundTripsDates() {
        LocalDate d1 = LocalDate.of(2026, 6, 1);
        LocalDate d2 = LocalDate.of(2026, 6, 15);
        Schedule schedule = Schedule.create(UUID.randomUUID(), input(
                PatternKind.EXPLICIT_DATES, Set.of(), 1, List.of(d2, d1), null, null));
        UUID id = schedule.id();
        em.persist(schedule);
        em.flush();
        em.clear();

        Schedule loaded = em.find(Schedule.class, id);
        assertThat(loaded.pattern().kind()).isEqualTo(PatternKind.EXPLICIT_DATES);
        assertThat(loaded.explicitDates()).containsExactly(d1, d2); // canonical ascending
        assertThat(loaded.weekdays()).isEmpty();
        assertThat(loaded.pattern().runs(d1)).isTrue();
        assertThat(loaded.pattern().runs(LocalDate.of(2026, 6, 2))).isFalse();
        assertThat(loaded.season().isBounded()).isFalse(); // all-absent season reads back as the unbounded default
    }

    @Test
    void weeklyPatternWithoutWeekdaysIsRejected() {
        assertThatThrownBy(() -> Schedule.create(UUID.randomUUID(), input(
                PatternKind.WEEKLY, Set.of(), 1, List.of(), null, null)))
                .isInstanceOf(CommercialsException.InvalidSchedule.class);
    }

    private ScheduleInput input(PatternKind kind, Set<DayOfWeek> weekdays, int interval, List<LocalDate> dates,
            LocalDate seasonFrom, LocalDate seasonUntil) {
        return new ScheduleInput(kind, weekdays, interval, dates, seasonFrom, seasonUntil,
                List.of("09:00"), CapacityKind.PER_DEPARTURE, 10, 48, 90); // lead 48h, horizon 90 days
    }
}
