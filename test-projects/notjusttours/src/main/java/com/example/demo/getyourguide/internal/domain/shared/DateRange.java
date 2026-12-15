package com.example.demo.getyourguide.internal.domain.shared;

import java.time.LocalDate;

/** Inclusive date window; a null endpoint represents an unbounded end. */
public record DateRange(
        LocalDate from,
        LocalDate until) {
}

