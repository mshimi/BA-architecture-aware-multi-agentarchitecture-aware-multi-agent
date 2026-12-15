package com.example.demo.catalog.internal.domain.commercials;

/** Whether a resolved departure is sellable. */
public enum DepartureStatus {
    /** The departure runs and has capacity, and no stop-sale shuts it. */
    OPEN,
    /** A stop-sale shuts this departure, or the summed allotment is zero. */
    CLOSED
}
