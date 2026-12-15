package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Itinerary — an ordered list of steps, each a per-language title + description. A reusable field input;
 * optional on the containing request, but when present {@code value} is required (may be empty to clear).
 */
public record ItineraryInput(
        @NotNull(message = "itinerary is required")
        List<ItineraryStep.Texts> value) {
}