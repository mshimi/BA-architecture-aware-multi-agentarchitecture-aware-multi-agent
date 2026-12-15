package com.example.demo.catalog.internal.domain.commercials.stopsale;

import java.util.List;

/**
 * Raw input for building a {@link StopSale}. At least one {@link PeriodInput} and a non-blank reason are
 * required; each period carries its own (optional) start times — empty closes the whole of each day in the range.
 */
public record StopSaleInput(List<PeriodInput> periods, String reason) {

    public StopSaleInput {
        periods = periods == null ? List.of() : List.copyOf(periods);
    }
}
