package com.example.demo.transfers.internal.web.storefront.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Request bodies for the public transfers storefront search. Owned by the storefront web slice. {@code public}
 * so the sibling storefront controller can reference these types across the sub-package boundary.
 */
public final class TransferSearchInputs {

    private TransferSearchInputs() {
    }

    /**
     * The journey to price: the passenger count, any selected extras (by id), and the trips to book — one trip
     * for a one-way journey, two for a round trip. {@code trips} is required (never null) and holds at most two.
     */
    public record SearchRequest(@Min(1) int pax, List<UUID> extras,
                                @NotEmpty @Size(max = 2) List<@Valid Trip> trips) {
    }

    /**
     * One trip of the journey — from {@code startLocation} to {@code targetLocation} on {@code date} at {@code
     * time}. All four are required; the pickup {@code time} lets the search apply each option's release lead to
     * the hour (rather than rounding it up to whole days).
     */
    public record Trip(@NotNull UUID startLocation, @NotNull UUID targetLocation, @NotNull LocalDate date,
                       @NotNull LocalTime time) {
    }
}
