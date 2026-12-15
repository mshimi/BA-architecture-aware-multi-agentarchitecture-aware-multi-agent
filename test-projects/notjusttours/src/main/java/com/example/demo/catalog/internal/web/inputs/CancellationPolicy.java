package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Cancellation policy payload. {@code name}/{@code notes} are optional (a default name is applied when
 * absent); the {@code tiers} are required (at least one) whenever a policy is supplied. Each tier's
 * {@code sortOrder} is derived by the domain, never supplied here.
 */
public class CancellationPolicy {

    /** Display name (optional). */
    @Size(max = 150, message = "cancellationPolicy.name must not exceed 150 characters")
    public String name;

    /** Free-text notes (optional). */
    @Size(max = 1000, message = "cancellationPolicy.notes must not exceed 1000 characters")
    public String notes;

    /** Refund tiers — required (at least one) whenever a cancellation policy is supplied. */
    @NotEmpty(message = "cancellationPolicy.tiers must not be empty")
    @Valid
    public List<CancellationTierInput> tiers;
}