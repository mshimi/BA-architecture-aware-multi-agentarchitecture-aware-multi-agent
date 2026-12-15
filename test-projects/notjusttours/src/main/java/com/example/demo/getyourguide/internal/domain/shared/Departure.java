package com.example.demo.getyourguide.internal.domain.shared;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** One dated activity start; zone/offset consistency will be validated with the business rules. */
public record Departure(
        LocalDate date,
        LocalTime startTime,
        ZoneId zone,
        ZoneOffset offset) {
}

