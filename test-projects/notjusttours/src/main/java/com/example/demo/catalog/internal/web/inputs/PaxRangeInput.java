package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;

/** Allowed party size: a minimum ({@code >= 1}) and an optional open-ended maximum (null = no upper limit). */
public class PaxRangeInput {

    /** Minimum party size; defaults to 1 when omitted. */
    @Min(value = 1, message = "paxRange.minPax must be >= 1")
    public Integer minPax = 1;

    /** Optional upper bound; null means open-ended. */
    @Min(value = 1, message = "paxRange.maxPax must be >= 1")
    public Integer maxPax;

    /** When set, the maximum must not be below the minimum (skipped until minPax is present). */
    @AssertTrue(message = "paxRange.maxPax must be >= paxRange.minPax")
    private boolean isRangeValid() {
        return minPax == null || maxPax == null || maxPax >= minPax;
    }
}
