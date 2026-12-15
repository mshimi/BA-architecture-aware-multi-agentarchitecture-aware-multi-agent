package com.example.demo.catalog.internal.domain.commercials.stopsale;

import java.time.LocalDate;
import java.util.List;

/**
 * Raw input for one {@link Period} of a stop-sale: the inclusive date range and the start times to shut within it
 * ({@code startTimes} empty = the whole of each day). The value object validates the range at construction.
 */
public record PeriodInput(LocalDate from, LocalDate to, List<String> startTimes) {

    public PeriodInput {
        startTimes = startTimes == null ? List.of() : List.copyOf(startTimes);
    }
}
