package com.example.demo.catalog.internal.domain.commercials;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A resolved departure on a specific date and slot — the read model an admin calendar consumes. {@code capacity}
 * is the summed base supply across the excursion's active schedules producing this departure; it is computed,
 * never stored.
 */
public record Departure(LocalDate date, LocalTime slot, int capacity, DepartureStatus status) {

    /** Whether the departure is sellable (open status and positive capacity). */
    public boolean isOpen() {
        return status == DepartureStatus.OPEN && capacity > 0;
    }
}
