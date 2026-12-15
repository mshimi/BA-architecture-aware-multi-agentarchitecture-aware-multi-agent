package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.ScheduleRow;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExcursionChannelScheduleSourceTest {
    @Test void usesResolvedExcursionLocalDateAndExcludesExhaustedExplicitSchedules() {
        var queries=mock(ExcursionQueries.class);var geography=mock(GeographyGateway.class);var schedules=mock(ScheduleViewJooqRepository.class);
        var row=mock(ExcursionRow.class);var id=UUID.randomUUID();var city=UUID.randomUUID();
        when(queries.byId(id)).thenReturn(Optional.of(row));when(row.cityId()).thenReturn(city);
        when(geography.cityZoneId(city)).thenReturn(Optional.of("America/Los_Angeles"));
        var clock=Clock.fixed(Instant.parse("2026-09-10T00:30:00Z"),ZoneOffset.UTC);
        var daily=mock(ScheduleRow.class);when(daily.patternKind()).thenReturn(PatternKind.DAILY);when(daily.startTimes()).thenReturn(List.of("14:00","08:00","14:00"));
        var expired=mock(ScheduleRow.class);when(expired.patternKind()).thenReturn(PatternKind.EXPLICIT_DATES);when(expired.explicitDates()).thenReturn(List.of(LocalDate.of(2026,9,8)));
        var current=mock(ScheduleRow.class);when(current.patternKind()).thenReturn(PatternKind.EXPLICIT_DATES);when(current.explicitDates()).thenReturn(List.of(LocalDate.of(2026,9,9)));when(current.startTimes()).thenReturn(List.of("09:00"));
        when(schedules.channelSchedules(id,LocalDate.of(2026,9,9))).thenReturn(List.of(daily,expired,current));
        var handler=new ExcursionChannelSourceQueriesHandler(queries,geography,schedules,clock);
        var source=handler.departureTimes(id).orElseThrow();
        assertThat(source.zoneId()).isEqualTo("America/Los_Angeles");
        assertThat(source.startTimes()).containsExactly(LocalTime.of(8,0),LocalTime.of(9,0),LocalTime.of(14,0));
        verify(expired,never()).startTimes();
        when(row.zoneId()).thenReturn("Pacific/Auckland");
        when(schedules.channelSchedules(id,LocalDate.of(2026,9,10))).thenReturn(List.of(daily));
        assertThat(handler.departureTimes(id).orElseThrow().zoneId()).isEqualTo("Pacific/Auckland");
        verify(schedules).channelSchedules(id,LocalDate.of(2026,9,10));
    }
    @Test void missingSourceAndMissingCityHaveExplicitFallbacks() {
        var queries=mock(ExcursionQueries.class);var geography=mock(GeographyGateway.class);var schedules=mock(ScheduleViewJooqRepository.class);
        var handler=new ExcursionChannelSourceQueriesHandler(queries,geography,schedules,Clock.fixed(Instant.parse("2026-09-09T12:00:00Z"),ZoneOffset.UTC));
        var id=UUID.randomUUID();when(queries.byId(id)).thenReturn(Optional.empty());
        assertThat(handler.departureTimes(id)).isEmpty();verifyNoInteractions(schedules);
        when(queries.byId(id)).thenReturn(Optional.of(mock(ExcursionRow.class)));
        when(schedules.channelSchedules(id,LocalDate.of(2026,9,9))).thenReturn(List.of());
        var source=handler.departureTimes(id).orElseThrow();
        assertThat(source.zoneId()).isEqualTo("Africa/Cairo");assertThat(source.startTimes()).isEmpty();verifyNoInteractions(geography);
    }
}
