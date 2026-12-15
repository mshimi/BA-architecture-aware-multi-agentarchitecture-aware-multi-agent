package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Q6: the admin listings' "active" filter must mean <em>currently selling</em>.
 *
 * <p>Both jOOQ repositories tested the window's <strong>start</strong> ({@code season_from >= today},
 * {@code departure_from >= today}), which asks whether the window has not yet opened. A schedule mid-season and a
 * price rule whose departure window opened last month — i.e. exactly the rows powering today's quotes — failed that
 * test and were listed as inactive, while the write side and the quote path (which correctly test the end bound)
 * disagreed. This pins the mid-window case in both directions so the two sides cannot drift apart again.
 */
@SpringBootTest
class CommercialsActiveWindowQueriesTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries excursions;

    @Autowired
    CommercialsQueries commercials;

    @Autowired
    OpenScheduleUseCase openSchedule;

    @Autowired
    IntroducePriceRuleUseCase introducePriceRule;

    private UUID seedExcursion(String title) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return excursions.bySlug(title.toLowerCase().replace(' ', '-')).orElseThrow().id();
    }

    @Test
    @Transactional
    void aScheduleMidSeasonCountsAsActive() {
        UUID id = seedExcursion("Q6 Schedule Mid Season");
        // Season opened a month ago and runs for another month — currently selling.
        openSchedule.execute(new OpenScheduleUseCase.Command(id, new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), TODAY.minusMonths(1), TODAY.plusMonths(1),
                List.of("09:00"), CapacityKind.PER_DEPARTURE, 20, null, null)));
        em.flush();

        assertThat(commercials.schedules(id, true, PageRequest.of(0, 50)).getContent())
                .as("a mid-season schedule is currently live, so it belongs in the active bucket")
                .hasSize(1);
        assertThat(commercials.schedules(id, false, PageRequest.of(0, 50)).getContent())
                .as("and must not also appear in the complement")
                .isEmpty();
    }

    @Test
    @Transactional
    void aScheduleWhoseSeasonHasEndedIsNotActive() {
        UUID id = seedExcursion("Q6 Schedule Past Season");
        openSchedule.execute(new OpenScheduleUseCase.Command(id, new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), TODAY.minusMonths(3), TODAY.minusMonths(1),
                List.of("09:00"), CapacityKind.PER_DEPARTURE, 20, null, null)));
        em.flush();

        assertThat(commercials.schedules(id, true, PageRequest.of(0, 50)).getContent()).isEmpty();
        assertThat(commercials.schedules(id, false, PageRequest.of(0, 50)).getContent()).hasSize(1);
    }

    @Test
    @Transactional
    void aPriceRuleMidDepartureWindowCountsAsActive() {
        UUID id = seedExcursion("Q6 Price Mid Window");
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(id, new PriceRuleInput(
                "50.00", List.of(), TODAY.minusMonths(1), TODAY.plusMonths(1), null, null, List.of(), 0)));
        em.flush();

        assertThat(commercials.prices(id, true, PageRequest.of(0, 50)).getContent())
                .as("a rule whose departure window is open today is what prices today's bookings")
                .hasSize(1);
        assertThat(commercials.prices(id, false, PageRequest.of(0, 50)).getContent()).isEmpty();
    }

    @Test
    @Transactional
    void aPriceRuleWithAnOpenEndedWindowCountsAsActive() {
        UUID id = seedExcursion("Q6 Price Open Ended");
        // departure_till null = never expires; the null case must not fall out of the active bucket.
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(id, new PriceRuleInput(
                "50.00", List.of(), TODAY.minusMonths(1), null, null, null, List.of(), 0)));
        em.flush();

        assertThat(commercials.prices(id, true, PageRequest.of(0, 50)).getContent()).hasSize(1);
        assertThat(commercials.prices(id, false, PageRequest.of(0, 50)).getContent()).isEmpty();
    }
}
