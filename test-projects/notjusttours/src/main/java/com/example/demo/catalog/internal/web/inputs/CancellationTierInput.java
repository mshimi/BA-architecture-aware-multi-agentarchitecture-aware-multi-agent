package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** One refund tier: {@code refundPercent}% back when cancelled at least {@code hoursBeforeDeparture} hours out. */
public class CancellationTierInput {

    @NotNull(message = "tier.hoursBeforeDeparture is required")
    @Min(value = 0, message = "tier.hoursBeforeDeparture must be >= 0")
    public Integer hoursBeforeDeparture;

    @NotNull(message = "tier.refundPercent is required")
    @Min(value = 0, message = "tier.refundPercent must be in [0,100]")
    @Max(value = 100, message = "tier.refundPercent must be in [0,100]")
    public Integer refundPercent;
}