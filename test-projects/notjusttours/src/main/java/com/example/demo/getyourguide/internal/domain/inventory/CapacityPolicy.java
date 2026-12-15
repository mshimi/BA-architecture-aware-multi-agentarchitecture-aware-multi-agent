package com.example.demo.getyourguide.internal.domain.inventory;

import java.time.LocalTime;
import java.util.Map;

/** Day-wide or independent per-departure allotment; capacity rules are not implemented yet. */
public sealed interface CapacityPolicy permits CapacityPolicy.Pooled, CapacityPolicy.PerDeparture {

    record Pooled(int allocatedUnits) implements CapacityPolicy {
    }

    record PerDeparture(Map<LocalTime, Integer> allocatedUnits) implements CapacityPolicy {
        public PerDeparture {
            allocatedUnits = Map.copyOf(allocatedUnits);
        }
    }
}

