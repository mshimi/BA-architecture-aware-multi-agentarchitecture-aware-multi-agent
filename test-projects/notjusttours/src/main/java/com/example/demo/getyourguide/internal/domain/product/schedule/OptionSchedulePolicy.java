package com.example.demo.getyourguide.internal.domain.product.schedule;

import com.example.demo.getyourguide.internal.domain.shared.DateRange;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

/** Selects source departures; the option retains one supplier product ID for every selected start. */
public sealed interface OptionSchedulePolicy
        permits OptionSchedulePolicy.InheritSourceDepartures, OptionSchedulePolicy.RestrictSourceDepartures {

    record InheritSourceDepartures() implements OptionSchedulePolicy {
    }

    /**
     * Filters real source occurrences by start time and inclusive date windows.
     * Empty dateRanges means no additional date restriction; it does not create departures.
     */
    record RestrictSourceDepartures(Set<LocalTime> startTimes, List<DateRange> dateRanges)
            implements OptionSchedulePolicy {
        public RestrictSourceDepartures {
            if (startTimes == null || startTimes.isEmpty() || startTimes.stream().anyMatch(java.util.Objects::isNull))
                throw new IllegalArgumentException("Select at least one source starting time");
            if (dateRanges == null || dateRanges.size() > 100)
                throw new IllegalArgumentException("At most 100 date windows are allowed");
            for (var range : dateRanges) {
                if (range == null || (range.from() == null && range.until() == null))
                    throw new IllegalArgumentException("Each date window needs a start or end date");
                if (range.from() != null && range.until() != null && range.from().isAfter(range.until()))
                    throw new IllegalArgumentException("A date window must end on or after its start");
            }
            startTimes = Set.copyOf(startTimes);
            dateRanges = dateRanges.stream().distinct().sorted(java.util.Comparator.comparing(DateRange::from,
                    java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())).thenComparing(DateRange::until,
                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))).toList();
        }
    }
}

