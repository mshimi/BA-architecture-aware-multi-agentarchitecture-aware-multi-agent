package com.example.demo.getyourguide.internal.domain.inventory;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;

/** GYG-owned whole services, independent of passenger seats and other channels' commitments. */
public record PrivateResourceCapacity(int resources, int participantsPerResource) {
    public PrivateResourceCapacity {
        if (resources < 0 || resources > 100 || participantsPerResource < 1 || participantsPerResource > 100)
            throw new IllegalArgumentException("Choose 0–100 private services and 1–100 passengers per service");
    }

    public SourceSeatSnapshot snapshot(ChannelEnvironment environment, UUID excursionId, LocalDate date,
            ZoneId zone, List<LocalTime> starts, long revision, Instant now) {
        var buckets = new LinkedHashMap<String, SourceSeatSnapshot.Seats>();
        starts.forEach(start -> buckets.put(start.toString(), new SourceSeatSnapshot.Seats(resources, 0)));
        return new SourceSeatSnapshot(environment, excursionId, date, zone, SourceSeatSnapshot.Scope.PER_DEPARTURE,
                revision, now, date.plusDays(1).atStartOfDay(zone).toInstant(), SourceSeatSnapshot.Origin.GYG_MANAGED,
                true, starts, buckets, CapacityUnit.GROUP, participantsPerResource);
    }
}
