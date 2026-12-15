package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Highlights — an ordered list of per-language bullets. A reusable field input; optional on the containing
 * request, but when present {@code value} is required (may be empty to clear).
 */
public record HighlightsInput(
        @NotNull(message = "highlights is required")
        List<Translated<String>> value) {
}