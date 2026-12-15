package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Body of a title edit: the reusable {@link TitleInput} (English required, no blank translations, ≤150 chars
 * each — validated via {@code @Valid} cascade) plus {@code updateSlug} — the user's explicit choice of whether
 * re-titling should also re-derive the URL slug.
 */
public record EditTitleRequest(
        @NotNull(message = "title is required") @Valid TitleInput title,
        boolean updateSlug) {
}
