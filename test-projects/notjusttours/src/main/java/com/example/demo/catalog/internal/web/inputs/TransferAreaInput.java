package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/** One per-area transfer rule: which area, the pickup window (minutes) and the transfer cost. */
public class TransferAreaInput {

    /** The area this rule applies to. */
    @NotNull(message = "transferArea.areaId is required")
    public UUID areaId;

    /** Transfer cost in the excursion's currency; 0 = included, positive = surcharge. */
    @NotNull(message = "transferArea.amount is required")
    @DecimalMin(value = "0.0", message = "transferArea.amount must be >= 0")
    public BigDecimal amount;

    /** Earliest pickup, in minutes before the excursion starts. */
    @NotNull(message = "transferArea.earliestMinutes is required")
    @Min(value = 0, message = "transferArea.earliestMinutes must be >= 0")
    public Integer earliestMinutes;

    /** Latest pickup, in minutes before the excursion starts. */
    @NotNull(message = "transferArea.latestMinutes is required")
    @Min(value = 0, message = "transferArea.latestMinutes must be >= 0")
    public Integer latestMinutes;

    /** The pickup window's latest bound must not be before its earliest (skipped until both are present). */
    @AssertTrue(message = "transferArea.latestMinutes must be >= transferArea.earliestMinutes")
    private boolean isPickupWindowValid() {
        return earliestMinutes == null || latestMinutes == null || latestMinutes >= earliestMinutes;
    }
}