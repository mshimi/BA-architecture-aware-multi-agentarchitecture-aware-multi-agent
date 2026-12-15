package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.commercial.schedule.CloseScheduleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleStatus;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** Smoke tests for the commercials schedule edit use cases: open a schedule, then close it (and a missing-id close). */
@SpringBootTest
class CommercialsScheduleEditsIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    OpenScheduleUseCase openSchedule;

    @Autowired
    CloseScheduleUseCase closeSchedule;

    private UUID seed() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Schedule Edits Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("schedule-edits-test").orElseThrow().id();
    }

    private static ScheduleInput dailyInput() {
        return new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), null, null,
                List.of("09:00"), CapacityKind.PER_DEPARTURE, 20, null, null);
    }

    @Test
    @Transactional
    void opensAndClosesASchedule() {
        UUID excursionId = seed();

        Result<UUID, CommercialsException> opened =
                openSchedule.execute(new OpenScheduleUseCase.Command(excursionId, dailyInput()));
        em.flush();

        assertThat(opened).isInstanceOf(Result.Success.class);
        UUID scheduleId = ((Result.Success<UUID, CommercialsException>) opened).value();

        Schedule after = em.find(Schedule.class, scheduleId);
        assertThat(after).isNotNull();
        assertThat(after.excursionId()).isEqualTo(excursionId);
        assertThat(after.status()).isEqualTo(ScheduleStatus.ACTIVE);
        assertThat(after.seats()).isEqualTo(20);
        assertThat(after.startTimes()).containsExactly("09:00");

        Result<Void, CommercialsException> closed =
                closeSchedule.execute(new CloseScheduleUseCase.Command(excursionId, scheduleId));
        em.flush();

        assertThat(closed).isInstanceOf(Result.Success.class);
        em.refresh(after);
        assertThat(after.status()).isEqualTo(ScheduleStatus.INACTIVE);
        assertThat(after.deactivatedAt()).isNotNull();
    }

    @Test
    @Transactional
    void closingAnUnknownScheduleFailsWithScheduleNotFound() {
        UUID excursionId = seed();

        Result<Void, CommercialsException> closed =
                closeSchedule.execute(new CloseScheduleUseCase.Command(excursionId, UUID.randomUUID()));

        assertThat(closed).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, CommercialsException>) closed).error())
                .isInstanceOf(CommercialsException.ScheduleNotFound.class);
    }
}
