package com.example.demo.getyourguide.internal.application.ports;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Current source schedule facts for preparation; actual dated occurrences remain catalog-owned. */
public interface OptionScheduleSourceGateway {
    Optional<Source> find(UUID excursionId);
    record Source(String zoneId, List<LocalTime> startTimes) {
        public Source { startTimes = List.copyOf(startTimes); }
    }
}
