package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.stopsale.Period;
import com.example.demo.catalog.internal.domain.commercials.stopsale.PeriodInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@link StopSale} periods {@code @ElementCollection} against a real PostgreSQL (Testcontainers): proves each
 * {@link Period} (a date range + its own {@link com.example.demo.catalog.internal.domain.commercials.kernel.StartTimes
 * StartTimes} JSON column) round-trips through the separate {@code excursion_stop_sale_periods} table, and that the
 * per-period coverage (slot-specific vs whole-day, in/out of range) behaves after reload.
 */
@SpringBootTest
class StopSalePeriodsPersistenceTest {

    @Autowired
    EntityManager em;

    @Test
    @Transactional
    void periodsRoundTripInTheirOwnTable() {
        StopSale sale = StopSale.create(UUID.randomUUID(), new StopSaleInput(List.of(
                new PeriodInput(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 7), List.of("14:00", "09:00")),
                new PeriodInput(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 3), List.of())), // whole day
                "Boat maintenance"));
        UUID id = sale.id();
        em.persist(sale);
        em.flush();
        em.clear();

        StopSale loaded = em.find(StopSale.class, id);
        assertThat(loaded.reason()).isEqualTo("Boat maintenance");
        assertThat(loaded.periods()).hasSize(2);
        assertThat(loaded.lastDate()).contains(LocalDate.of(2026, 8, 3));

        // the slot-specific period: its StartTimes VO round-trips as a canonical, ascending array
        Period slotted = loaded.periods().stream()
                .filter(p -> p.from().equals(LocalDate.of(2026, 7, 1))).findFirst().orElseThrow();
        assertThat(slotted.startTimes().values()).containsExactly("09:00", "14:00");
        assertThat(loaded.covers(LocalDate.of(2026, 7, 3), LocalTime.of(9, 0))).isTrue();   // listed slot, in range
        assertThat(loaded.covers(LocalDate.of(2026, 7, 3), LocalTime.of(11, 0))).isFalse(); // slot not listed

        // the whole-day period shuts every slot in its range
        Period wholeDay = loaded.periods().stream()
                .filter(p -> p.from().equals(LocalDate.of(2026, 8, 1))).findFirst().orElseThrow();
        assertThat(wholeDay.isWholeDay()).isTrue();
        assertThat(loaded.covers(LocalDate.of(2026, 8, 2), LocalTime.of(16, 30))).isTrue();
        assertThat(loaded.covers(LocalDate.of(2026, 9, 1), LocalTime.of(9, 0))).isFalse(); // outside every range
    }

    @Test
    void aPeriodEndingBeforeItStartsIsRejected() {
        assertThatThrownBy(() -> StopSale.create(UUID.randomUUID(), new StopSaleInput(List.of(
                new PeriodInput(LocalDate.of(2026, 7, 7), LocalDate.of(2026, 7, 1), List.of())), "reason")))
                .isInstanceOf(CommercialsException.InvalidStopSale.class);
    }

    @Test
    void aStopSaleWithNoPeriodsIsRejected() {
        assertThatThrownBy(() -> StopSale.create(UUID.randomUUID(), new StopSaleInput(List.of(), "reason")))
                .isInstanceOf(CommercialsException.InvalidStopSale.class);
    }
}
