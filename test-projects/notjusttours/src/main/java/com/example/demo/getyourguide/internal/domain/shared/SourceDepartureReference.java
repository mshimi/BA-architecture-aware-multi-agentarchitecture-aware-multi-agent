package com.example.demo.getyourguide.internal.domain.shared;

import java.util.UUID;

/** Stable source excursion and the actual departure backing a channel occurrence. */
public record SourceDepartureReference(
        UUID excursionId,
        Departure departure) {
}

