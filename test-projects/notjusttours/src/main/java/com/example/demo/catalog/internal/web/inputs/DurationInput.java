package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The length of an excursion in minutes (strictly positive). */
public class DurationInput {

    @NotNull(message = "duration.minutes is required")
    @Min(value = 1, message = "duration.minutes must be > 0")
    public Integer minutes;
}