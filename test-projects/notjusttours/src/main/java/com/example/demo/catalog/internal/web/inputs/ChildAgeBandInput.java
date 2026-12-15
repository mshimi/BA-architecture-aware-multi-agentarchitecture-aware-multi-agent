package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** One inclusive age range and the fraction (0..100) of the adult price a child in it pays. */
public class ChildAgeBandInput {

    /** Optional label for the band. */
    @Size(max = 100, message = "band.label must not exceed 100 characters")
    public String label;

    @NotNull(message = "band.ageFrom is required")
    @Min(value = 0, message = "band.ageFrom must be >= 0")
    public Integer ageFrom;

    @NotNull(message = "band.ageTo is required")
    @Min(value = 0, message = "band.ageTo must be >= 0")
    @Max(value = 18, message = "band.ageTo must be <= 18")
    public Integer ageTo;

    @NotNull(message = "band.percentage is required")
    @Min(value = 0, message = "band.percentage must be in [0,100]")
    @Max(value = 100, message = "band.percentage must be in [0,100]")
    public Integer percentage;

    /** The band's lower bound must not exceed its upper bound (skipped until both are present). */
    @AssertTrue(message = "band.ageFrom must be <= band.ageTo")
    private boolean isAgeRangeValid() {
        return ageFrom == null || ageTo == null || ageFrom <= ageTo;
    }
}