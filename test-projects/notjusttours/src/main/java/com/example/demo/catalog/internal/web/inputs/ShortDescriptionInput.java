package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.SupportedLanguages;
import com.example.demo.shared.domain.i18n.TranslationLength;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;

/**
 * Per-language short description — no blank translations, at most 300 chars each. A reusable field input;
 * optional on the containing request, but when present {@code value} is required.
 */
public record ShortDescriptionInput(
        @NotNull(message = "shortDescription is required")
        @SupportedLanguages
        @NoBlankTranslations
        @TranslationLength(max = 300)
        Translated<String> value) {
}